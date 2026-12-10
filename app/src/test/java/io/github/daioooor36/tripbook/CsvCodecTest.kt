package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.CsvCodec
import io.github.daioooor36.tripbook.domain.Payment
import io.github.daioooor36.tripbook.domain.Settler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvCodecTest {
    // 구글 시트 '파일 > 다운로드 > CSV' 형식 (합계 행 포함)
    private val sheetCsv = """
        일차,항목명,카테고리,금액,통화,환율,원화,환급액(엔),결산액(엔),결산액(원)
        여행준비,에어프레미아 항공권,항공,"798,600",KRW,,"798,600",,,
        여행준비,에어포터(캐리어 배송),교통,"2,420",JPY,840,"20,328",,,
        1 일차,빔즈 스텔라플레이스 (면세),쇼핑,"20,900",JPY,840,"175,560","1,586","19,314","162,238"
        2 일차,카페 란반 모닝세트 (현금),식비,"2,000",JPY,840,"16,800",,,
        2 일차,"JR 삿포로>미나미오타루 (2인, IC카드)",교통,"1,600",JPY,840,"13,440",,,
        3 일차,유니클로 도큐백화점 (12/6 후리스 2장 반품),쇼핑,"-5,480",JPY,840,"-46,032",,,
        ,,,,,,,,,
        ▼ 통화별 금액,,,,,,,,,
        JPY,,,"214,887",,,,"10,586",,
        KRW,,,"1,168,243",,,,,,
        ▼ 총금액 (원화),,,,,,"2,973,294",,,
    """.trimIndent()

    @Test
    fun parsesGoogleSheetExport() {
        val r = CsvCodec.parse(sheetCsv)
        assertEquals(6, r.rows.size)
        assertEquals(4, r.skipped) // ▼ 행 2개 + 통화별 합계 2개

        val flight = r.rows[0]
        assertEquals(0, flight.day)
        assertEquals(Category.FLIGHT, flight.category)
        assertEquals(798_600.0, flight.amount, 0.0)
        assertEquals(1.0, flight.rate, 0.0)

        val beams = r.rows[2]
        assertEquals(1, beams.day)
        assertEquals(8.4, beams.rate, 1e-9) // 100엔 = 840원
        assertEquals(1586.0, beams.refund, 0.0)

        assertEquals(Payment.CASH, r.rows[3].payment)
        assertEquals(Payment.IC, r.rows[4].payment)
        assertEquals(-5480.0, r.rows[5].amount, 0.0)
        assertEquals(listOf("JPY", "KRW"), r.currencies)
    }

    @Test
    fun krwMatchesSheet() {
        val rows = CsvCodec.parse(sheetCsv).rows
        val ex = CsvCodec.toExpenses(rows, 1, listOf("나"), 0)
        assertEquals(20_328L, ex[1].krw)
        assertEquals(175_560L, ex[2].krw)
        assertEquals(162_238L, ex[2].netKrw)
        assertEquals(-46_032L, ex[5].krw)
    }

    @Test
    fun exportThenImportRoundTrips() {
        val trip = Trip(id = 1, name = "삿포로", currencies = listOf("JPY", "KRW"), members = listOf("나", "민지"))
        val expenses = listOf(
            Expense(id = 1, tripId = 1, day = 1, title = "라멘, 교자", category = Category.FOOD, amount = 2760.0, currency = "JPY", rate = 8.4, shared = true, paidBy = 1, sortKey = 1),
            Expense(id = 2, tripId = 1, day = 2, title = "면세 \"쇼핑\"", category = Category.SHOPPING, amount = 9578.0, currency = "JPY", rate = 8.4, refund = 819.0, payment = Payment.CASH, memo = "여권\n지참", sortKey = 2),
        )
        val csv = CsvCodec.export(trip, expenses)
        assertTrue(csv.startsWith("﻿"))
        val back = CsvCodec.parse(csv)
        assertEquals(2, back.rows.size)
        assertEquals("라멘, 교자", back.rows[0].title)
        assertTrue(back.rows[0].shared)
        assertEquals("민지", back.rows[0].payer)
        assertEquals(8.4, back.rows[0].rate, 1e-9)
        assertEquals("면세 \"쇼핑\"", back.rows[1].title)
        assertEquals(819.0, back.rows[1].refund, 0.0)
        assertEquals(Payment.CASH, back.rows[1].payment)
        assertEquals("여권\n지참", back.rows[1].memo)
    }

    @Test
    fun decodesCp949() {
        val bytes = "일차,항목명,금액\n1일차,라멘,1000\n".toByteArray(charset("MS949"))
        val r = CsvCodec.parse(CsvCodec.decode(bytes))
        assertEquals("라멘", r.rows.single().title)
    }

    @Test
    fun settlesSharedExpenses() {
        fun e(krw: Double, paidBy: Int, shared: Boolean = true) = Expense(
            tripId = 1, day = 1, title = "x", category = Category.FOOD, amount = krw, currency = "KRW", rate = 1.0, shared = shared, paidBy = paidBy,
        )
        val s = Settler.settle(listOf("나", "A", "B"), listOf(e(30_000.0, 0), e(9_000.0, 1), e(5_000.0, 2, shared = false)))
        assertEquals(39_000L, s.sharedTotal)
        assertEquals(13_000L, s.perPerson)
        // A는 9,000 결제 → 4,000 보냄, B는 13,000 보냄, 나는 17,000 받음
        assertEquals(17_000L, s.members[0].balance)
        assertEquals(2, s.transfers.size)
        assertEquals(17_000L, s.transfers.sumOf { it.amount })
        assertTrue(s.transfers.all { it.to == 0 })
        assertEquals(18_000L, s.members[2].totalSpent) // 13,000 부담 + 5,000 개인
    }
}
