package io.github.daioooor36.tripbook.domain

import io.github.daioooor36.tripbook.data.Expense
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToLong

data class CategoryStat(val category: Category, val krw: Long, val ratio: Float, val count: Int)

data class LedgerSummary(
    /** 원화 환산 총액 (환급 전) */
    val totalKrw: Long,
    val refundKrw: Long,
    /** 환급 반영 결산액 */
    val netKrw: Long,
    /** 통화별 금액 합계 (결제 통화 기준) */
    val byCurrency: List<Pair<String, Double>>,
    val refundByCurrency: List<Pair<String, Double>>,
) {
    companion object {
        fun of(expenses: List<Expense>): LedgerSummary {
            val byCurrency = expenses.groupBy { it.currency }
                .map { (code, list) -> code to list.sumOf { it.amount } }
                .sortedWith(compareBy({ it.first == "KRW" }, { it.first }))
            val refunds = expenses.filter { it.refund != 0.0 }.groupBy { it.currency }
                .map { (code, list) -> code to list.sumOf { it.refund } }
            return LedgerSummary(
                totalKrw = expenses.sumOf { it.krw },
                refundKrw = expenses.sumOf { it.refundKrw },
                netKrw = expenses.sumOf { it.netKrw },
                byCurrency = byCurrency,
                refundByCurrency = refunds,
            )
        }
    }
}

object Stats {
    fun byCategory(expenses: List<Expense>, applyRefund: Boolean): List<CategoryStat> {
        val sums = expenses.groupBy { it.category }.mapValues { (_, l) ->
            (if (applyRefund) l.sumOf { it.netKrw } else l.sumOf { it.krw }) to l.size
        }
        val total = sums.values.sumOf { it.first }.coerceAtLeast(1)
        return sums.map { (c, v) -> CategoryStat(c, v.first, v.first.toFloat() / total, v.second) }
            .sortedByDescending { it.krw }
    }

    fun byDay(expenses: List<Expense>, applyRefund: Boolean): List<Pair<Int, Long>> =
        expenses.groupBy { it.day }.map { (d, l) -> d to (if (applyRefund) l.sumOf { it.netKrw } else l.sumOf { it.krw }) }
            .sortedBy { it.first }

    fun byPayment(expenses: List<Expense>): List<Pair<Payment, Long>> =
        expenses.groupBy { it.payment }.map { (p, l) -> p to l.sumOf { it.krw } }.sortedByDescending { it.second }
}

// ---------- 1/N 정산 ----------

data class MemberBalance(
    val index: Int,
    val name: String,
    /** 공동경비 중 이 사람이 결제한 금액 */
    val paidShared: Long,
    /** 공동경비 1/N 부담액 */
    val share: Long,
    /** 공동경비가 아닌 개인 지출 */
    val personal: Long,
) {
    /** +면 받을 돈, -면 보낼 돈 */
    val balance: Long get() = paidShared - share
    /** 이번 여행에서 이 사람이 실제로 쓴 돈 */
    val totalSpent: Long get() = share + personal
}

data class Transfer(val from: Int, val to: Int, val amount: Long)

data class Settlement(
    val sharedTotal: Long,
    val perPerson: Long,
    val members: List<MemberBalance>,
    val transfers: List<Transfer>,
)

object Settler {
    /** 환급 반영 결산액(원화)으로 1/N 정산 */
    fun settle(members: List<String>, expenses: List<Expense>): Settlement {
        val n = members.size.coerceAtLeast(1)
        val shared = expenses.filter { it.shared }
        val sharedTotal = shared.sumOf { it.netKrw }
        val paid = LongArray(n)
        val personal = LongArray(n)
        for (e in expenses) {
            val who = e.paidBy.coerceIn(0, n - 1)
            if (e.shared) paid[who] += e.netKrw else personal[who] += e.netKrw
        }
        // 1원 단위 나머지는 앞사람부터 1원씩 더 부담해 합계를 맞춘다
        val base = Math.floorDiv(sharedTotal, n.toLong())
        val remainder = (sharedTotal - base * n).toInt()
        val balances = members.mapIndexed { i, name ->
            MemberBalance(i, name, paid[i], base + if (i < remainder) 1 else 0, personal[i])
        }
        return Settlement(sharedTotal, (sharedTotal.toDouble() / n).roundToLong(), balances, transfers(balances))
    }

    /** 받을 사람/보낼 사람을 큰 금액부터 짝지어 송금 횟수를 줄인다 */
    private fun transfers(balances: List<MemberBalance>): List<Transfer> {
        val creditors = balances.filter { it.balance > 0 }.map { it.index to it.balance }
            .sortedByDescending { it.second }.toMutableList()
        val debtors = balances.filter { it.balance < 0 }.map { it.index to -it.balance }
            .sortedByDescending { it.second }.toMutableList()
        val result = mutableListOf<Transfer>()
        var ci = 0
        var di = 0
        while (ci < creditors.size && di < debtors.size) {
            val (c, cAmt) = creditors[ci]
            val (d, dAmt) = debtors[di]
            val x = min(cAmt, dAmt)
            if (x > 0) result += Transfer(d, c, x)
            creditors[ci] = c to (cAmt - x)
            debtors[di] = d to (dAmt - x)
            if (creditors[ci].second == 0L) ci++
            if (debtors[di].second == 0L) di++
        }
        return result.filter { abs(it.amount) > 0 }
    }
}
