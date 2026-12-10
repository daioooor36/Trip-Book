package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.CsvCodec
import io.github.daioooor36.tripbook.domain.Exact
import io.github.daioooor36.tripbook.domain.LedgerImporter
import io.github.daioooor36.tripbook.domain.LedgerSummary
import io.github.daioooor36.tripbook.domain.Payment
import io.github.daioooor36.tripbook.domain.Settler
import io.github.daioooor36.tripbook.domain.XlsxReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class CsvCodecTest {
    // 구글 시트 '파일 > 다운로드 > CSV' 형식 (합계 행 포함). 값은 예시
    private val sheetCsv = """
        일차,항목명,카테고리,금액,통화,환율,원화,환급액(엔),결산액(엔),결산액(원)
        여행준비,왕복 항공권,항공,"500,000",KRW,,"500,000",,,
        여행준비,공항 수하물 배송,교통,"2,420",JPY,840,"20,328",,,
        1 일차,편집숍 (면세),쇼핑,"20,900",JPY,840,"175,560","1,586","19,314","162,238"
        2 일차,카페 모닝세트 (현금),식비,"2,000",JPY,840,"16,800",,,
        2 일차,"JR 시내>항구 (2인, IC카드)",교통,"1,600",JPY,840,"13,440",,,
        3 일차,의류 매장 (후리스 반품),쇼핑,"-5,480",JPY,840,"-46,032",,,
        ,,,,,,,,,
        ▼ 통화별 금액,,,,,,,,,
        JPY,,,"21,440",,,,"1,586",,
        KRW,,,"500,000",,,,,,
        ▼ 총금액 (원화),,,,,,"680,096",,,
    """.trimIndent()

    // 트리플 '가계부 내보내기(CSV)' 형식. 이름·금액은 예시
    private val tripleCsv = "﻿" + """
        일차,항목명,카테고리,금액,통화,통화 당 원화,원화 환산,장소,나만보기 비용,결제한 사람,결제한 사람 수,나눠 낼 사람,나눠 낼 사람 수
        "여행준비","단체 티켓","관광","80,000","KRW","1","80,000","","X","가람, 나래, 다솜, 라온","4","가람, 나래, 다솜, 라온","4"
        "여행준비","야키니꾸","식비","48,000","JPY","9.3125","447,000","","X","나래","1","라온, 가람, 나래","3"
        "여행준비","eSIM","기타","2,900","KRW","1","2,900","","O","","0","","0"
        "1 일차","호텔","숙소","30,000","JPY","9.3125","279,375","Hotel Example","X","가람","1","가람","1"
        "2 일차","라멘 (현금)","식비","2,760","JPY","9.3125","25,702.5","","X","가람","1","가람, 다솜","2"


        ▼ 통화별 금액
        "KRW","82,900"
        "JPY","80,760"

        ▼ 총금액
        "KRW","834,978"
    """.trimIndent()

    @Test
    fun exactKrw() {
        assertEquals(20_328L, Exact.krw(2420.0, 8.4))
        assertEquals(3_730L, Exact.krw(444.0, 8.4))        // 3729.6
        assertEquals(-46_032L, Exact.krw(-5480.0, 8.4))
        assertEquals(116_106L, Exact.krw(12345.0, 9.4051)) // 116105.9595
        assertEquals(1L, Exact.krw(0.5, 1.0))
        assertEquals(-1L, Exact.krw(-0.5, 1.0))            // 음수도 대칭
    }

    @Test
    fun parsesGoogleSheetExport() {
        val r = CsvCodec.parse(sheetCsv)
        assertEquals(6, r.rows.size)

        val flight = r.rows[0]
        assertEquals(0, flight.day)
        assertEquals(Category.FLIGHT, flight.category)
        assertEquals(500_000.0, flight.amount, 0.0)
        assertEquals(1.0, flight.rate, 0.0)

        val shop = r.rows[2]
        assertEquals(1, shop.day)
        assertEquals(8.4, shop.rate, 1e-9) // 100엔 = 840원
        assertEquals(1586.0, shop.refund, 0.0)

        assertEquals(Payment.CASH, r.rows[3].payment)
        assertEquals(Payment.IC, r.rows[4].payment)
        assertEquals(-5480.0, r.rows[5].amount, 0.0)
        assertEquals(listOf("JPY", "KRW"), r.currencies)

        val ex = CsvCodec.toExpenses(r.rows, 1, listOf("나"), 0)
        assertEquals(20_328L, ex[1].krw)
        assertEquals(175_560L, ex[2].krw)
        assertEquals(162_238L, ex[2].netKrw)
        assertEquals(-46_032L, ex[5].krw)
        assertEquals(680_096L, LedgerSummary.of(ex).totalKrw)
    }

    @Test
    fun parsesTripleExport() {
        val r = CsvCodec.parse(tripleCsv)
        assertEquals(5, r.rows.size)
        assertEquals(setOf("가람", "나래", "다솜", "라온"), r.people.toSet())
        assertEquals(9.3125, r.rows[1].rate, 0.0)           // '통화 당 원화' = 1엔당
        assertTrue(r.rows[2].privateOnly)                    // 나만보기 비용
        assertEquals("Hotel Example", r.rows[3].place)
        assertEquals(Payment.CASH, r.rows[4].payment)

        // 가람 = 나
        val members = listOf("가람") + r.people.filter { it != "가람" }
        val ex = CsvCodec.toExpenses(r.rows, 1, members, 0)
        val n = members.size
        // 단체 티켓: 4명이 결제하고 4명이 나눔 → 각자 자기 몫
        assertEquals(4, ex[0].payersOf(n).size)
        assertTrue(ex[0].shared)
        // 야키니꾸: 나래가 결제, 3명이 나눔
        assertEquals(members.indexOf("나래"), ex[1].paidBy)
        assertEquals(setOf("라온", "가람", "나래").map(members::indexOf).toSet(), ex[1].splitAmong(n).toSet())
        // eSIM(나만보기) → 나의 개인 지출
        assertTrue(ex[2].isPersonal(n))
        assertEquals(0, ex[2].paidBy)
        // 호텔: 가람 결제, 가람만 → 개인
        assertTrue(ex[3].isPersonal(n))
        // 총액: 트리플은 합계 후 반올림(834,978), 앱은 건별 반올림 → 건수 이내 차이
        val total = LedgerSummary.of(ex).totalKrw
        assertTrue("총액 $total", kotlin.math.abs(total - 834_978L) <= ex.size)
        assertTrue(Settler.settle(members, ex).verified)
    }

    @Test
    fun exportThenImportRoundTrips() {
        val trip = Trip(id = 1, name = "테스트 여행", currencies = listOf("JPY", "KRW"), members = listOf("나", "민지", "준호"))
        val expenses = listOf(
            Expense(id = 1, tripId = 1, day = 1, title = "라멘, 교자", category = Category.FOOD, amount = 2760.0, currency = "JPY", rate = 8.4, shared = true, paidBy = 1, sortKey = 1, place = "역 앞"),
            Expense(id = 2, tripId = 1, day = 2, title = "면세 \"쇼핑\"", category = Category.SHOPPING, amount = 9578.0, currency = "JPY", rate = 8.4, refund = 819.0, payment = Payment.CASH, memo = "여권\n지참", sortKey = 2),
            Expense(id = 3, tripId = 1, day = 2, title = "택시", category = Category.TRANSPORT, amount = 3000.0, currency = "JPY", rate = 8.4, shared = true, paidBy = 0, participants = listOf(0, 2), sortKey = 3),
            Expense(id = 4, tripId = 1, day = 3, title = "케이크", category = Category.FOOD, amount = 1000.0, currency = "JPY", rate = 8.4, shared = true, paidBy = 0, coPayers = listOf(0, 1), participants = listOf(0, 1, 2), sortKey = 4),
        )
        val csv = CsvCodec.export(trip, expenses)
        assertTrue(csv.startsWith("﻿"))
        val back = CsvCodec.parse(csv)
        assertEquals(4, back.rows.size)
        val again = CsvCodec.toExpenses(back.rows, 1, trip.members, 0)
        val n = trip.members.size
        for ((a, b) in expenses.zip(again)) {
            assertEquals(a.title, b.title)
            assertEquals(a.krw, b.krw)
            assertEquals(a.netKrw, b.netKrw)
            assertEquals(a.payment, b.payment)
            assertEquals(a.memo, b.memo)
            assertEquals(a.place, b.place)
            assertEquals(a.payersOf(n), b.payersOf(n))
            assertEquals(a.splitAmong(n), b.splitAmong(n))
            assertEquals(a.isPersonal(n), b.isPersonal(n))
        }
    }

    @Test
    fun decodesCp949() {
        val bytes = "일차,항목명,금액\n1일차,라멘,1000\n".toByteArray(charset("MS949"))
        val r = CsvCodec.parse(CsvCodec.decode(bytes))
        assertEquals("라멘", r.rows.single().title)
    }

    @Test
    fun nfdHeadersAndNames() {
        // macOS 파일 이름·엑셀에서 온 자모 분리(NFD) 한글
        val nfd = java.text.Normalizer.normalize(tripleCsv, java.text.Normalizer.Form.NFD)
        val r = CsvCodec.parse(nfd)
        assertEquals(5, r.rows.size)
        assertTrue("가람" in r.people)
    }

    @Test
    fun fileNameGivesTripNameAndDate() {
        val (name, date) = LedgerImporter.nameAndDate("251121_오사카 가계부")
        assertEquals("오사카", name)
        assertEquals(LocalDate.of(2025, 11, 21).toEpochDay(), date)
        assertEquals("제주" to null, LedgerImporter.nameAndDate("제주 가계부"))
    }

    @Test
    fun readsXlsxWithMultipleSheets() {
        val bytes = xlsx(
            "오사카" to listOf(listOf("일차", "항목명", "카테고리", "금액", "통화", "통화 당 원화"), listOf("1 일차", "라멘", "식비", 1000, "JPY", 9.5)),
            "요약" to listOf(listOf("카테고리", "금액"), listOf("식비", 9500)),
            "나고야" to listOf(listOf("일차", "항목명", "카테고리", "금액", "통화", "통화 당 원화"), listOf("2 일차", "우동", "식비", 800, "JPY", 9.5)),
        )
        assertTrue(XlsxReader.isXlsx(bytes))
        val parsed = LedgerImporter.parseFile("트리플 가계부.xlsx", bytes)
        assertEquals(listOf("오사카", "나고야"), parsed.map { it.name }) // 요약 시트는 건너뜀
        assertEquals("라멘", parsed[0].result.rows.single().title)
        assertEquals(9.5, parsed[1].result.rows.single().rate, 0.0)
    }

    @Test
    fun foreignFileGivesClearError() {
        val e = runCatching { LedgerImporter.parseFile("x.csv", "a,b\n1,2\n".toByteArray()) }.exceptionOrNull()
        assertTrue(e is LedgerImporter.ImportException)
        assertFalse(e!!.message.isNullOrBlank())
    }

    /** 테스트용 최소 xlsx (인라인 문자열 + 숫자) */
    private fun xlsx(vararg sheets: Pair<String, List<List<Any>>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
            put("xl/workbook.xml", """<?xml version="1.0"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                sheets.mapIndexed { i, (n, _) -> """<sheet name="$n" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") + "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } + "</Relationships>")
            sheets.forEachIndexed { i, (_, rows) ->
                val body = rows.mapIndexed { r, cells ->
                    "<row r=\"${r + 1}\">" + cells.mapIndexed { c, v ->
                        val ref = "${'A' + c}${r + 1}"
                        if (v is Number) "<c r=\"$ref\"><v>$v</v></c>" else "<c r=\"$ref\" t=\"inlineStr\"><is><t>$v</t></is></c>"
                    }.joinToString("") + "</row>"
                }.joinToString("")
                put("xl/worksheets/sheet${i + 1}.xml", """<?xml version="1.0"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$body</sheetData></worksheet>""")
            }
        }
        return out.toByteArray()
    }
}
