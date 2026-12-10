package io.github.daioooor36.tripbook.domain

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 여행별 가계부 CSV.
 *
 * 내보내기 열 순서는 사용자 구글 시트 가계부(일차, 항목명, 카테고리, 금액, 통화, 환율, 원화, 환급액, 결산액, 결산액(원))와 같고,
 * 앱 전용 열(결제수단, 공동경비, 결제자, 메모, 나눌 사람, 장소)을 뒤에 덧붙인다.
 *
 * 가져오기는 열 이름으로 찾기 때문에 다음 형식을 모두 읽는다.
 * - 트립북 CSV (위 형식)
 * - 구글 시트 가계부 (앞 10개 열)
 * - 트리플 '가계부 내보내기(CSV)' / NOL 엑셀:
 *   일차, 항목명, 카테고리, 금액, 통화, 통화 당 원화, 원화 환산, 장소, 나만보기 비용, 결제한 사람, 결제한 사람 수, 나눠 낼 사람, 나눠 낼 사람 수
 */
object CsvCodec {
    val HEADER = listOf(
        "일차", "항목명", "카테고리", "금액", "통화", "환율", "원화",
        "환급액", "결산액", "결산액(원)", "결제수단", "공동경비", "결제자", "메모", "나눌 사람", "장소",
    )

    // ---------- 내보내기 ----------

    fun export(trip: Trip, expenses: List<Expense>): String {
        val n = trip.members.size
        fun names(list: List<Int>) = list.joinToString("/") { trip.members.getOrElse(it) { "?" } }
        val sb = StringBuilder()
        sb.append('﻿') // 엑셀에서 한글이 깨지지 않도록 BOM
        sb.appendRow(HEADER)
        for (e in expenses.sortedWith(compareBy({ it.day }, { it.sortKey }, { it.id }))) {
            val c = Currencies.get(e.currency)
            val hasRefund = e.refund != 0.0
            val personal = e.isPersonal(n)
            sb.appendRow(
                listOf(
                    if (e.day <= 0) "여행준비" else "${e.day} 일차",
                    e.title,
                    e.category.label,
                    plain(e.amount, c.decimals),
                    c.code,
                    if (c.code == "KRW") "" else plain(Money.quoteRate(e.rate, c.code), 4),
                    e.krw.toString(),
                    if (hasRefund) plain(e.refund, c.decimals) else "",
                    if (hasRefund) plain(e.net, c.decimals) else "",
                    if (hasRefund) e.netKrw.toString() else "",
                    e.payment.label,
                    if (personal) "" else "O",
                    names(e.payersOf(n)),
                    e.memo,
                    if (personal) "" else names(e.splitAmong(n)),
                    e.place,
                )
            )
        }
        return sb.toString()
    }

    private fun plain(v: Double, decimals: Int): String {
        if (decimals == 0 || v == Math.rint(v)) return v.roundToLong().toString()
        return java.math.BigDecimal(v.toString()).setScale(decimals, java.math.RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString()
    }

    private fun StringBuilder.appendRow(cells: List<String>) {
        cells.forEachIndexed { i, cell ->
            if (i > 0) append(',')
            if (cell.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
                append('"').append(cell.replace("\"", "\"\"")).append('"')
            } else append(cell)
        }
        append("\r\n")
    }

    // ---------- 가져오기 ----------

    data class Row(
        val day: Int,
        val title: String,
        val category: Category,
        val amount: Double,
        val currency: String,
        /** 1단위당 원화 */
        val rate: Double,
        val refund: Double,
        val payment: Payment,
        /** '공동경비' 열이 O (트립북·시트 형식) */
        val sharedFlag: Boolean,
        /** 결제한 사람 이름 (여러 명 가능, 비어 있으면 '나') */
        val payers: List<String>,
        val memo: String,
        /** 나눌 사람 이름 (비어 있고 sharedFlag면 전원) */
        val participants: List<String> = emptyList(),
        /** 트리플 '나만보기 비용' = O : 정산과 무관한 내 지출 */
        val privateOnly: Boolean = false,
        val place: String = "",
    )

    data class Result(val rows: List<Row>, val skipped: Int) {
        val currencies: List<String>
            get() = rows.groupingBy { it.currency }.eachCount()
                .entries.sortedWith(compareBy({ it.key == "KRW" }, { -it.value })).map { it.key }

        /** 통화별 마지막으로 쓰인 환율 */
        val rates: Map<String, Double>
            get() = rows.filter { it.currency != "KRW" }.associate { it.currency to it.rate }

        /** 등장하는 사람 이름 (결제자 + 나눌 사람, 많이 나온 순) */
        val people: List<String>
            get() = rows.flatMap { it.payers + it.participants }
                .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

        val maxDay: Int get() = rows.maxOfOrNull { it.day } ?: 0

        /** '나'를 다른 이름으로 바꾼다 (예: 트리플의 '민지' → 여행의 0번 동행자) */
        fun renamePerson(from: String, to: String): Result = if (from == to) this else copy(rows = rows.map { r ->
            r.copy(
                payers = r.payers.map { if (it == from) to else it }.distinct(),
                participants = r.participants.map { if (it == from) to else it }.distinct(),
            )
        })
    }

    /** 바이트 → 문자열. UTF-8이 아니면 엑셀 한글 CSV(CP949)로 읽는다. */
    fun decode(bytes: ByteArray): String {
        val utf8 = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("MS949"))
        }.removePrefix("﻿")
    }

    fun parse(text: String, defaultRates: (String) -> Double = { Currencies.get(it).defaultKrw }): Result =
        parseTable(splitCsv(text.removePrefix("﻿")), defaultRates)

    /** 가계부 형식의 머리글 행 위치 (없으면 -1) */
    fun headerIndex(table: List<List<String>>): Int =
        table.indexOfFirst { row -> row.any { nfc(it) == "항목명" } && row.any { nfc(it).startsWith("금액") } }

    /** macOS 파일·엑셀에서 온 한글 자모 분리(NFD)를 합친다 */
    fun nfc(s: String): String = Normalizer.normalize(s.trim().removePrefix("﻿"), Normalizer.Form.NFC)

    private val YES = setOf("O", "Y", "YES", "TRUE", "1", "예", "공동", "V", "✓")

    fun parseTable(table: List<List<String>>, defaultRates: (String) -> Double = { Currencies.get(it).defaultKrw }): Result {
        val headerIndex = headerIndex(table)
        if (headerIndex < 0) throw IllegalArgumentException("첫 줄에 '항목명'과 '금액' 열이 필요합니다.")
        val header = table[headerIndex].map(::nfc)

        // 접두사가 같은 열이 여러 개면(예: '결제한 사람', '결제한 사람 수') 앞의 것을 쓴다
        fun col(vararg prefixes: String): Int =
            header.indexOfFirst { h -> prefixes.any { p -> h.startsWith(p) } }

        val cDay = col("일차", "날짜", "Day")
        val cTitle = col("항목명", "항목", "내용")
        val cCategory = col("카테고리", "분류")
        val cAmount = col("금액")
        val cCurrency = header.indexOfFirst { it == "통화" }.takeIf { it >= 0 } ?: col("통화")
        val cRateQuoted = col("환율")                    // 트립북·시트: 100엔 = 840 (표기 단위)
        val cRatePerUnit = col("통화 당 원화", "통화당 원화") // 트리플: 1엔 = 9.31 같은 1단위당 원화
        val cKrw = col("원화")                           // '원화', '원화 환산'
        val cRefund = col("환급")
        val cPayment = col("결제수단", "결제 수단")
        val cShared = col("공동")
        val cPayer = col("결제자", "결제한 사람")
        val cMemo = col("메모")
        val cParticipants = col("나눌 사람", "나눌사람", "나눠 낼 사람", "나눠낼 사람", "참여자")
        val cPrivate = col("나만보기", "나만 보기")
        val cPlace = col("장소")

        val rows = mutableListOf<Row>()
        var skipped = 0
        for (r in table.drop(headerIndex + 1)) {
            if (r.all { it.isBlank() }) continue
            fun cell(i: Int) = if (i in r.indices) nfc(r[i]) else ""

            val day = if (cDay >= 0) Days.parse(cell(cDay)) else 1
            val amount = Money.parse(cell(cAmount))
            val title = cell(cTitle)
            if (day == null || amount == null || title.isEmpty()) {
                skipped++ // 요약 행(▼ 통화별 금액 등)이나 잘못된 행
                continue
            }
            val code = cell(cCurrency).uppercase().ifEmpty { "KRW" }
            val krwCell = if (cKrw >= 0) Money.parse(cell(cKrw)) else null
            val perUnit = if (cRatePerUnit >= 0) Money.parse(cell(cRatePerUnit)) else null
            val quoted = if (cRateQuoted >= 0) Money.parse(cell(cRateQuoted)) else null
            val rate = resolveRate(code, amount, quoted, perUnit, krwCell, defaultRates)
            val payment = (if (cPayment >= 0) Payment.parse(cell(cPayment)) else null) ?: Payment.guessFromTitle(title)
            rows += Row(
                day = day,
                title = title,
                category = if (cCategory >= 0) Category.parse(cell(cCategory)) else Category.ETC,
                amount = amount,
                currency = code,
                rate = rate,
                refund = if (cRefund >= 0) Money.parse(cell(cRefund)) ?: 0.0 else 0.0,
                payment = payment,
                sharedFlag = cShared >= 0 && cell(cShared).uppercase() in YES,
                payers = if (cPayer >= 0) splitNames(cell(cPayer)) else emptyList(),
                memo = cell(cMemo),
                participants = if (cParticipants >= 0) splitNames(cell(cParticipants)) else emptyList(),
                privateOnly = cPrivate >= 0 && cell(cPrivate).uppercase() in YES,
                place = cell(cPlace),
            )
        }
        return Result(rows, skipped)
    }

    /**
     * 1단위당 원화 결정. 우선순위: 트리플 '통화 당 원화' → '환율'(표기 단위) → '원화'/금액.
     * '환율'과 '원화'가 둘 다 있는데 서로 맞지 않으면(단위가 다른 CSV) '원화' 기준으로 바로잡는다.
     */
    private fun resolveRate(
        code: String,
        amount: Double,
        quoted: Double?,
        perUnit: Double?,
        krw: Double?,
        defaultRates: (String) -> Double,
    ): Double {
        if (code == "KRW") return 1.0
        if (perUnit != null && perUnit > 0) return perUnit
        val unit = Currencies.get(code).quoteUnit
        val fromQuote = quoted?.takeIf { it > 0 }?.div(unit)
        val fromKrw = if (krw != null && amount != 0.0) krw / amount else null
        return when {
            fromQuote != null && fromKrw != null -> {
                if (abs(amount * fromQuote - krw!!) <= maxOf(2.0, abs(krw) * 0.01)) fromQuote
                else if (fromKrw > 0) fromKrw else fromQuote
            }
            fromQuote != null -> fromQuote
            fromKrw != null && fromKrw > 0 -> fromKrw
            else -> defaultRates(code)
        }
    }

    /** "민지, 준호" / "민지/준호" → [민지, 준호] */
    fun splitNames(text: String): List<String> =
        text.split(',', '/', ';', '·', '|', '\n').map { nfc(it) }.filter { it.isNotEmpty() }.distinct()

    /** RFC 4180 CSV 파서 (따옴표, 줄바꿈 포함 셀 지원) */
    fun splitCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        cell.append('"'); i++
                    } else inQuotes = false
                } else cell.append(ch)
            } else when (ch) {
                '"' -> inQuotes = true
                ',' -> { row.add(cell.toString()); cell.clear() }
                '\r' -> {}
                '\n' -> { row.add(cell.toString()); cell.clear(); rows.add(row); row = mutableListOf() }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString()); rows.add(row)
        }
        return rows
    }

    /**
     * 가져온 행을 여행의 지출로 변환. 이름은 members 순번으로 바꾼다 (members[0] = 나).
     * - 결제자가 없으면 나(0번)
     * - 트리플 '나만보기 비용'은 나의 개인 지출
     * - 나눌 사람이 결제자 한 명뿐이면 개인 지출, 그 외에는 나눠 내는 지출
     */
    fun toExpenses(rows: List<Row>, tripId: Long, members: List<String>, baseSortKey: Long): List<Expense> =
        rows.mapIndexed { i, r ->
            fun idx(names: List<String>) = names.mapNotNull { p -> members.indexOf(p).takeIf { it >= 0 } }.distinct().sorted()
            val payers = if (r.privateOnly) listOf(0) else idx(r.payers).ifEmpty { listOf(0) }
            val parts = if (r.privateOnly) emptyList() else idx(r.participants)
            val shared = !r.privateOnly && (
                (r.sharedFlag && parts.isEmpty()) ||
                    (parts.isNotEmpty() && !(parts.size == 1 && payers == parts))
                )
            Expense(
                tripId = tripId,
                day = r.day,
                title = r.title,
                category = r.category,
                amount = r.amount,
                currency = r.currency,
                rate = r.rate,
                refund = r.refund,
                payment = r.payment,
                shared = shared,
                paidBy = payers.first(),
                coPayers = if (payers.size > 1) payers else emptyList(),
                participants = if (shared) parts else emptyList(),
                memo = r.memo,
                place = r.place,
                sortKey = baseSortKey + i,
            )
        }
}
