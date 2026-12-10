package io.github.daioooor36.tripbook.domain

import io.github.daioooor36.tripbook.data.Expense
import kotlin.math.abs
import kotlin.math.min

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
//
// 정확성 원칙 (실제 송금 금액이므로 1원도 틀리면 안 된다)
// 1. 모든 금액은 원 단위 정수(Long). 외화→원화는 Exact.krw(10진수 반올림)로 지출마다 한 번만 바꾼다.
// 2. 지출 한 건의 결산 원화를 나눌 사람 수로 나누고, 나머지 원은 결제자부터(결제자가 빠져 있으면 순번대로) 1원씩 더 부담한다.
//    → 지출마다 '부담액 합계 = 지출 금액'이 정확히 성립한다.
// 3. 사람별 잔액 = 결제한 금액 − 부담액. 모든 사람의 잔액 합은 항상 0.
// 4. 송금 목록은 잔액에서만 만들고, 각 사람의 (받는 돈 − 보내는 돈) = 잔액이 되는지 verify()로 검산한다.

data class MemberBalance(
    val index: Int,
    val name: String,
    /** 나눠 내는 지출 중 이 사람이 결제한 금액 */
    val paidShared: Long,
    /** 나눠 내는 지출 중 이 사람의 부담액 */
    val share: Long,
    /** 혼자 부담한 개인 지출 */
    val personal: Long,
) {
    /** +면 받을 돈, -면 보낼 돈 */
    val balance: Long get() = paidShared - share
    /** 이번 여행에서 이 사람이 실제로 쓴 돈 (내 몫 + 개인 지출) */
    val totalSpent: Long get() = share + personal
}

data class Transfer(val from: Int, val to: Int, val amount: Long)

data class Settlement(
    /** 나눠 내는 지출 합계 */
    val sharedTotal: Long,
    val sharedCount: Int,
    val members: List<MemberBalance>,
    val transfers: List<Transfer>,
) {
    /** 검산: 부담 합계 = 공동 지출 합계, 잔액 합 = 0, 송금 결과가 잔액과 일치 */
    val verified: Boolean get() = Settler.verify(this)
}

object Settler {
    /** 지출 한 건을 사람별 부담액으로 나눈다. 반환 배열의 합은 정확히 e.netKrw */
    fun shares(e: Expense, memberCount: Int): LongArray {
        val n = memberCount.coerceAtLeast(1)
        val result = LongArray(n)
        val among = e.splitAmong(n)
        val payer = e.payersOf(n).first()
        val total = e.netKrw
        val k = among.size.toLong()
        val base = Math.floorDiv(total, k)
        val remainder = (total - base * k).toInt() // 0 ≤ remainder < k
        val ordered = if (payer in among) listOf(payer) + among.filter { it != payer } else among
        ordered.forEachIndexed { i, m -> result[m] = base + if (i < remainder) 1 else 0 }
        return result
    }

    /** 지출 한 건의 결제액을 결제한 사람들에게 나눈다 (여러 명이 나눠 결제한 경우). 합은 정확히 e.netKrw */
    fun payments(e: Expense, memberCount: Int): LongArray {
        val n = memberCount.coerceAtLeast(1)
        val result = LongArray(n)
        val payers = e.payersOf(n)
        val total = e.netKrw
        val k = payers.size.toLong()
        val base = Math.floorDiv(total, k)
        val remainder = (total - base * k).toInt()
        payers.forEachIndexed { i, m -> result[m] = base + if (i < remainder) 1 else 0 }
        return result
    }

    /** 특정 사람의 부담액 */
    fun shareOf(e: Expense, memberCount: Int, member: Int): Long =
        shares(e, memberCount).getOrElse(member) { 0L }

    fun settle(members: List<String>, expenses: List<Expense>): Settlement {
        val n = members.size.coerceAtLeast(1)
        val paid = LongArray(n)
        val share = LongArray(n)
        val personal = LongArray(n)
        var sharedTotal = 0L
        var sharedCount = 0
        for (e in expenses) {
            if (e.isPersonal(n)) {
                personal[e.payersOf(n).first()] += e.netKrw
                continue
            }
            sharedTotal += e.netKrw
            sharedCount++
            val p = payments(e, n)
            val s = shares(e, n)
            for (i in 0 until n) { paid[i] += p[i]; share[i] += s[i] }
        }
        val names = (0 until n).map { members.getOrElse(it) { "?" } }
        val balances = names.mapIndexed { i, name -> MemberBalance(i, name, paid[i], share[i], personal[i]) }
        return Settlement(sharedTotal, sharedCount, balances, transfers(balances))
    }

    /** 받을 사람/보낼 사람을 큰 금액부터 짝지어 송금 횟수를 줄인다 (같은 금액이면 순번 순, 결과는 항상 같다) */
    private fun transfers(balances: List<MemberBalance>): List<Transfer> {
        val creditors = balances.filter { it.balance > 0 }.map { it.index to it.balance }
            .sortedWith(compareByDescending<Pair<Int, Long>> { it.second }.thenBy { it.first }).toMutableList()
        val debtors = balances.filter { it.balance < 0 }.map { it.index to -it.balance }
            .sortedWith(compareByDescending<Pair<Int, Long>> { it.second }.thenBy { it.first }).toMutableList()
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

    fun verify(s: Settlement): Boolean {
        if (s.members.sumOf { it.share } != s.sharedTotal) return false
        if (s.members.sumOf { it.paidShared } != s.sharedTotal) return false
        if (s.members.sumOf { it.balance } != 0L) return false
        if (s.transfers.any { it.amount <= 0 || it.from == it.to }) return false
        return s.members.all { m ->
            val received = s.transfers.filter { it.to == m.index }.sumOf { it.amount }
            val sent = s.transfers.filter { it.from == m.index }.sumOf { it.amount }
            received - sent == m.balance
        }
    }

    /** 카카오톡 등으로 보낼 정산 결과 텍스트 */
    fun shareText(tripName: String, s: Settlement): String = buildString {
        appendLine("[$tripName] 1/N 정산")
        appendLine("함께 쓴 돈 ${Money.krw(s.sharedTotal)} (${s.sharedCount}건)")
        appendLine()
        if (s.transfers.isEmpty()) appendLine("보낼 돈이 없어요")
        s.transfers.forEach { t ->
            appendLine("${s.members[t.from].name} → ${s.members[t.to].name}  ${Money.krw(t.amount)}")
        }
        appendLine()
        s.members.forEach { m ->
            appendLine("${m.name}: 결제 ${Money.krw(m.paidShared)} / 부담 ${Money.krw(m.share)}")
        }
        append("- 트립북")
    }
}
