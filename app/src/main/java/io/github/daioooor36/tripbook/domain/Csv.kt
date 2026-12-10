package io.github.daioooor36.tripbook.domain

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 여행별 가계부 CSV.
 *
 * 열 순서는 구글 시트 가계부(일차, 항목명, 카테고리, 금액, 통화, 환율, 원화, 환급액, 결산액, 결산액(원))와 같고,
 * 앱 전용 열(결제수단, 공동경비, 결제자, 메모)을 뒤에 덧붙인다.
 * 가져오기는 열 이름으로 찾기 때문에 앞의 10개 열만 있는 시트 CSV도 그대로 읽는다.
 */
object CsvCodec {
    val HEADER = listOf(
        "일차", "항목명", "카테고리", "금액", "통화", "환율", "원화",
        "환급액", "결산액", "결산액(원)", "결제수단", "공동경비", "결제자", "메모",
    )

    // ---------- 내보내기 ----------

    fun export(trip: Trip, expenses: List<Expense>): String {
        val sb = StringBuilder()
        sb.append('﻿') // 엑셀에서 한글이 깨지지 않도록 BOM
        sb.appendRow(HEADER)
        for (e in expenses.sortedWith(compareBy({ it.day }, { it.sortKey }, { it.id }))) {
            val c = Currencies.get(e.currency)
            val hasRefund = e.refund != 0.0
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
                    if (e.shared) "O" else "",
                    trip.members.getOrElse(e.paidBy) { trip.members.firstOrNull() ?: "나" },
                    e.memo,
                )
            )
        }
        return sb.toString()
    }

    private fun plain(v: Double, decimals: Int): String {
        if (decimals == 0 || v == Math.rint(v)) return v.roundToLong().toString()
        return java.math.BigDecimal(v).setScale(decimals, java.math.RoundingMode.HALF_UP)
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
        val shared: Boolean,
        val payer: String?,
        val memo: String,
    )

    data class Result(val rows: List<Row>, val skipped: Int) {
        val currencies: List<String>
            get() = rows.groupingBy { it.currency }.eachCount()
                .entries.sortedWith(compareBy({ it.key == "KRW" }, { -it.value })).map { it.key }

        /** 통화별 마지막으로 쓰인 환율 */
        val rates: Map<String, Double>
            get() = rows.filter { it.currency != "KRW" }.associate { it.currency to it.rate }

        val payers: List<String> get() = rows.mapNotNull { it.payer?.takeIf(String::isNotBlank) }.distinct()
        val maxDay: Int get() = rows.maxOfOrNull { it.day } ?: 0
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

    fun parse(text: String, defaultRates: (String) -> Double = { Currencies.get(it).defaultKrw }): Result {
        val table = splitCsv(text.removePrefix("﻿"))
        val headerIndex = table.indexOfFirst { row -> row.any { it.trim() == "항목명" } && row.any { it.trim().startsWith("금액") } }
        if (headerIndex < 0) throw IllegalArgumentException("CSV 첫 줄에 '항목명'과 '금액' 열이 필요합니다.")
        val header = table[headerIndex].map { it.trim() }

        fun col(vararg prefixes: String): Int =
            header.indexOfFirst { h -> prefixes.any { p -> h.startsWith(p) } }

        val cDay = col("일차", "날짜", "Day")
        val cTitle = col("항목명", "항목", "내용")
        val cCategory = col("카테고리", "분류")
        val cAmount = col("금액")
        val cCurrency = col("통화")
        val cRate = col("환율")
        val cKrw = header.indexOfFirst { it == "원화" || it.startsWith("원화") }
        val cRefund = col("환급")
        val cPayment = col("결제수단", "결제 수단")
        val cShared = col("공동")
        val cPayer = col("결제자")
        val cMemo = col("메모")

        val rows = mutableListOf<Row>()
        var skipped = 0
        for (r in table.drop(headerIndex + 1)) {
            if (r.all { it.isBlank() }) continue
            fun cell(i: Int) = if (i in r.indices) r[i].trim() else ""

            val day = if (cDay >= 0) Days.parse(cell(cDay)) else 1
            val amount = Money.parse(cell(cAmount))
            val title = cell(cTitle)
            if (day == null || amount == null || title.isEmpty()) {
                skipped++ // 요약 행(▼ 통화별 금액 등)이나 잘못된 행
                continue
            }
            val code = cell(cCurrency).uppercase().ifEmpty { "KRW" }
            val krwCell = if (cKrw >= 0) Money.parse(cell(cKrw)) else null
            val rate = resolveRate(code, amount, Money.parse(cell(cRate)), krwCell, defaultRates)
            val payment = (if (cPayment >= 0) Payment.parse(cell(cPayment)) else null) ?: Payment.guessFromTitle(title)
            val sharedText = cell(cShared).uppercase()
            rows += Row(
                day = day,
                title = title,
                category = if (cCategory >= 0) Category.parse(cell(cCategory)) else Category.ETC,
                amount = amount,
                currency = code,
                rate = rate,
                refund = if (cRefund >= 0) Money.parse(cell(cRefund)) ?: 0.0 else 0.0,
                payment = payment,
                shared = sharedText in setOf("O", "Y", "YES", "TRUE", "1", "예", "공동", "V", "✓"),
                payer = if (cPayer >= 0) cell(cPayer).ifEmpty { null } else null,
                memo = cell(cMemo),
            )
        }
        return Result(rows, skipped)
    }

    private fun resolveRate(
        code: String,
        amount: Double,
        quoted: Double?,
        krw: Double?,
        defaultRates: (String) -> Double,
    ): Double {
        if (code == "KRW") return 1.0
        val unit = Currencies.get(code).quoteUnit
        val fromQuote = quoted?.takeIf { it > 0 }?.div(unit)
        val fromKrw = if (krw != null && amount != 0.0) krw / amount else null
        return when {
            fromQuote != null && fromKrw != null -> {
                // 환율 표기 단위가 다른 CSV(예: 1엔 = 8.4원)도 원화 열로 바로잡는다
                if (abs(amount * fromQuote - krw!!) <= maxOf(2.0, abs(krw) * 0.01)) fromQuote
                else if (fromKrw > 0) fromKrw else fromQuote
            }
            fromQuote != null -> fromQuote
            fromKrw != null && fromKrw > 0 -> fromKrw
            else -> defaultRates(code)
        }
    }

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

    /** 가져온 행을 여행의 지출로 변환. 결제자 이름은 members 인덱스로 바꾼다. */
    fun toExpenses(rows: List<Row>, tripId: Long, members: List<String>, baseSortKey: Long): List<Expense> =
        rows.mapIndexed { i, r ->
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
                shared = r.shared,
                paidBy = r.payer?.let { p -> members.indexOf(p).takeIf { it >= 0 } } ?: 0,
                memo = r.memo,
                sortKey = baseSortKey + i,
            )
        }
}
