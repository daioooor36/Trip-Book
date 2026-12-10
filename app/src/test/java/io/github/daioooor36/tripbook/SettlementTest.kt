package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Settler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 1/N 정산은 실제 송금 금액이므로 1원도 틀리면 안 된다. 손 계산 예시 + 무작위 대량 검증 */
class SettlementTest {
    private fun krw(amount: Long, paidBy: Int, among: List<Int>? = null, payers: List<Int> = emptyList()) = Expense(
        tripId = 1, day = 1, title = "x", category = Category.FOOD, amount = amount.toDouble(), currency = "KRW", rate = 1.0,
        shared = among == null || among.size > 1 || among != listOf(paidBy), paidBy = paidBy,
        participants = among.orEmpty(), coPayers = payers,
    )

    @Test
    fun simpleThreePeople() {
        // 나 30,000(전원) / A 9,000(전원) / B 5,000(혼자)
        val s = Settler.settle(listOf("나", "A", "B"), listOf(krw(30_000, 0), krw(9_000, 1), krw(5_000, 2, listOf(2))))
        assertEquals(39_000L, s.sharedTotal)
        assertEquals(listOf(13_000L, 13_000L, 13_000L), s.members.map { it.share })
        assertEquals(17_000L, s.members[0].balance)
        assertEquals(17_000L, s.transfers.sumOf { it.amount })
        assertTrue(s.transfers.all { it.to == 0 })
        assertEquals(18_000L, s.members[2].totalSpent) // 13,000 부담 + 5,000 개인
        assertTrue(s.verified)
    }

    @Test
    fun remainderGoesToPayerFirst() {
        // 10,000원을 3명이 나눔 → 3,334(결제자) + 3,333 + 3,333
        val e = krw(10_000, 1, listOf(0, 1, 2))
        val shares = Settler.shares(e, 3)
        assertEquals(10_000L, shares.sum())
        assertEquals(3_334L, shares[1])
        assertEquals(3_333L, shares[0])
        // 결제자가 빠진 경우: 앞 순번부터
        val e2 = krw(10_000, 0, listOf(1, 2))
        assertEquals(listOf(0L, 5_000L, 5_000L), Settler.shares(e2, 3).toList())
        val e3 = krw(10_001, 0, listOf(1, 2))
        assertEquals(listOf(0L, 5_001L, 5_000L), Settler.shares(e3, 3).toList())
    }

    @Test
    fun subsetAndMultiPayer() {
        // 술값 9,000원: A가 결제, 나·A만 나눔 (B는 안 마심)
        // 택시 6,000원: 나와 B가 3,000원씩 나눠 결제, 3명이 나눔
        val s = Settler.settle(
            listOf("나", "A", "B"),
            listOf(krw(9_000, 1, listOf(0, 1)), krw(6_000, 0, listOf(0, 1, 2), payers = listOf(0, 2))),
        )
        assertEquals(listOf(4_500L + 2_000L, 4_500L + 2_000L, 2_000L), s.members.map { it.share })
        assertEquals(listOf(3_000L, 9_000L, 3_000L), s.members.map { it.paidShared })
        assertTrue(s.verified)
        assertEquals(0L, s.members.sumOf { it.balance })
    }

    @Test
    fun foreignCurrencyAndRefund() {
        val e = Expense(
            tripId = 1, day = 1, title = "면세", category = Category.SHOPPING, amount = 20_900.0, currency = "JPY", rate = 8.4,
            refund = 1_586.0, shared = true, paidBy = 0,
        )
        // 175,560 − 13,322 = 162,238 을 2명이 나눔
        assertEquals(162_238L, e.netKrw)
        assertEquals(listOf(81_119L, 81_119L), Settler.shares(e, 2).toList())
    }

    /** 무작위 여행 2만 개: 금액·인원·외화·환불·여러 결제자·일부만 나누기를 섞어도 항상 합계가 맞아야 한다 */
    @Test
    fun randomTripsAlwaysBalanceToTheWon() {
        val rnd = Random(20261210)
        repeat(20_000) { trip ->
            val n = rnd.nextInt(1, 11)
            val members = (0 until n).map { "m$it" }
            val expenses = (0 until rnd.nextInt(0, 40)).map {
                val foreign = rnd.nextBoolean()
                val amount = if (foreign) rnd.nextInt(-3_000, 80_000).toDouble() else rnd.nextLong(-50_000, 3_000_000).toDouble()
                val rate = if (foreign) listOf(8.4, 9.4051, 9.5103, 1400.0, 0.055).random(rnd) else 1.0
                val among = (0 until n).filter { rnd.nextInt(3) > 0 }.ifEmpty { listOf(rnd.nextInt(n)) }
                val payers = (0 until n).shuffled(rnd).take(if (rnd.nextInt(10) == 0) rnd.nextInt(1, n + 1) else 1).sorted()
                Expense(
                    tripId = 1, day = 1, title = "e", category = Category.ETC, amount = amount, currency = if (foreign) "JPY" else "KRW",
                    rate = rate, refund = if (rnd.nextInt(8) == 0) rnd.nextInt(0, 2_000).toDouble() else 0.0,
                    shared = rnd.nextInt(5) > 0, paidBy = payers.first(),
                    coPayers = if (payers.size > 1) payers else emptyList(),
                    participants = if (rnd.nextBoolean()) emptyList() else among,
                )
            }
            val s = Settler.settle(members, expenses)
            assertTrue("trip $trip", s.verified)
            // 지출 한 건씩: 부담액 합 = 결제액 합 = 결산 원화
            for (e in expenses) {
                assertEquals(e.netKrw, Settler.shares(e, n).sum())
                assertEquals(e.netKrw, Settler.payments(e, n).sum())
            }
            // 사람별 총 사용액 합 = 전체 결산 원화
            assertEquals(expenses.sumOf { it.netKrw }, s.members.sumOf { it.totalSpent })
            // 송금 횟수는 최대 (받을 사람 + 보낼 사람 − 1)
            val movers = s.members.count { it.balance != 0L }
            assertTrue(s.transfers.size <= (movers - 1).coerceAtLeast(0))
        }
    }
}
