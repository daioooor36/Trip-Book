package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.LedgerSummary
import io.github.daioooor36.tripbook.domain.Settler
import io.github.daioooor36.tripbook.domain.Stats
import io.github.daioooor36.tripbook.domain.TaxRefund
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaxRefundTest {
    @Test
    fun japanTaxIncludedWithFee() {
        // 세금 포함 ¥22,000, 10% → 세금 ¥2,000, 수수료 1.55% → ¥341, 환급 ¥1,659
        val r = TaxRefund.calculate(22000.0, 10.0, 1.55, taxIncluded = true, decimals = 0)
        assertEquals(2000.0, r.tax, 0.0)
        assertEquals(341.0, r.fee, 0.0)
        assertEquals(1659.0, r.refund, 0.0)
    }

    @Test
    fun roundingDirection() {
        // ¥20,900 → 세금 1,900, 수수료 323.95 → 324(올림), 환급 1,576
        val r = TaxRefund.calculate(20900.0, 10.0, 1.55, true, 0)
        assertEquals(1900.0, r.tax, 0.0)
        assertEquals(324.0, r.fee, 0.0)
        assertEquals(1576.0, r.refund, 0.0)
        // ¥5,555 → 세금 505(505.0), 수수료 0 → 505
        assertEquals(505.0, TaxRefund.calculate(5555.0, 10.0, 0.0, true, 0).refund, 0.0)
        // 8% 식품: ¥5,400 → 400
        assertEquals(400.0, TaxRefund.calculate(5400.0, 8.0, 0.0, true, 0).refund, 0.0)
    }

    @Test
    fun taxExcludedAndDecimals() {
        // 세금 별도 $100, 8.875% → $8.87(버림), 수수료 0
        val r = TaxRefund.calculate(100.0, 8.875, 0.0, taxIncluded = false, decimals = 2)
        assertEquals(8.87, r.tax, 1e-9)
        assertEquals(8.87, r.refund, 1e-9)
        // €120 세금 포함 20%, 수수료 3% → 세금 20.00, 수수료 3.60, 환급 16.40
        val e = TaxRefund.calculate(120.0, 20.0, 3.0, true, 2)
        assertEquals(16.40, e.refund, 1e-9)
    }

    @Test
    fun feeLargerThanTaxGivesZero() {
        assertEquals(0.0, TaxRefund.calculate(1000.0, 10.0, 20.0, true, 0).refund, 0.0)
    }

    /** 면세 환급이 결산액·통계·정산에 들어가는지 */
    @Test
    fun refundFlowsIntoTotalsAndSettlement() {
        val shop = Expense(
            tripId = 1, day = 1, title = "면세 쇼핑", category = Category.SHOPPING, amount = 22000.0, currency = "JPY",
            rate = 9.0, refund = 1659.0, shared = true, paidBy = 0,
        )
        val food = Expense(
            tripId = 1, day = 1, title = "라멘", category = Category.FOOD, amount = 3000.0, currency = "JPY",
            rate = 9.0, shared = true, paidBy = 1,
        )
        assertEquals(198_000L, shop.krw)
        assertEquals(14_931L, shop.refundKrw)
        assertEquals(183_069L, shop.netKrw)
        val sum = LedgerSummary.of(listOf(shop, food))
        assertEquals(225_000L, sum.totalKrw)
        assertEquals(14_931L, sum.refundKrw)
        assertEquals(210_069L, sum.netKrw)
        // 통계: 결제 금액 vs 환급 반영
        assertEquals(198_000L, Stats.byCategory(listOf(shop, food), applyRefund = false).first { it.category == Category.SHOPPING }.krw)
        assertEquals(183_069L, Stats.byCategory(listOf(shop, food), applyRefund = true).first { it.category == Category.SHOPPING }.krw)
        // 정산은 환급 반영액(결산액) 기준
        val s = Settler.settle(listOf("나", "A"), listOf(shop, food))
        assertEquals(210_069L, s.sharedTotal)
        assertTrue(s.verified)
        // 나: 183,069 결제, 부담 105,035(나머지 1원 결제자) → 받을 돈 78,034
        assertEquals(78_034L, s.transfers.single().amount)
    }
}
