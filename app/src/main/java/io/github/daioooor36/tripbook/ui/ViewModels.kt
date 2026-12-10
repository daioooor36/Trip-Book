package io.github.daioooor36.tripbook.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Repository
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.CsvCodec
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Payment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TripCard(val trip: Trip, val totalKrw: Long, val count: Int)

class HomeViewModel(private val repo: Repository) : ViewModel() {
    val trips: StateFlow<List<TripCard>?> = combine(repo.trips, repo.allExpenses) { trips, expenses ->
        val byTrip = expenses.groupBy { it.tripId }
        trips.map { t -> byTrip[t.id].orEmpty().let { TripCard(t, it.sumOf { e -> e.krw }, it.size) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    fun saveTrip(trip: Trip, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        if (trip.id == 0L) onCreated(repo.createTrip(trip)) else repo.updateTrip(trip)
    }

    fun deleteTrip(trip: Trip) = viewModelScope.launch { repo.deleteTrip(trip) }

    fun importNewTrip(name: String, bytes: ByteArray, onCreated: (Long) -> Unit) = viewModelScope.launch {
        runCatching {
            val result = CsvCodec.parse(CsvCodec.decode(bytes))
            if (result.rows.isEmpty()) error("가져올 지출 내역이 없습니다.")
            val id = repo.importAsNewTrip(name, result)
            _message.value = "${result.rows.size}건을 가져왔어요" +
                if (result.skipped > 0) " (요약·빈 행 ${result.skipped}줄 제외)" else ""
            id
        }.onSuccess(onCreated).onFailure { _message.value = "가져오기 실패: ${it.message}" }
    }
}

/** 지출 입력 폼 상태. 접기/펼치기로 화면 배치가 바뀌어도 입력 중인 내용이 유지되도록 ViewModel에 둔다. */
data class ExpenseDraft(
    val id: Long = 0,
    val sortKey: Long? = null,
    val day: Int,
    val title: String = "",
    val category: Category = Category.FOOD,
    val amountText: String = "",
    val isRefund: Boolean = false,
    val currency: String,
    /** 표기 단위 기준 환율 (100엔 = 840원 → "840") */
    val rateText: String,
    val refundText: String = "",
    val payment: Payment = Payment.CARD,
    val shared: Boolean = false,
    val paidBy: Int = 0,
    val memo: String = "",
) {
    val amount: Double? get() = Money.parse(amountText)?.let { if (isRefund) -kotlin.math.abs(it) else kotlin.math.abs(it) }
    val krwPerUnit: Double? get() = if (currency == "KRW") 1.0 else Money.parse(rateText)?.div(Currencies.get(currency).quoteUnit)
    val isValid: Boolean get() = amount != null && amount != 0.0 && (krwPerUnit ?: 0.0) > 0

    fun toExpense(tripId: Long): Expense = Expense(
        id = id,
        tripId = tripId,
        day = day,
        title = title.trim().ifEmpty { category.label },
        category = category,
        amount = amount ?: 0.0,
        currency = currency,
        rate = krwPerUnit ?: 1.0,
        refund = Money.parse(refundText) ?: 0.0,
        payment = payment,
        shared = shared,
        paidBy = paidBy,
        memo = memo.trim(),
        sortKey = sortKey ?: System.currentTimeMillis(),
    )

    companion object {
        fun rateText(trip: Trip, code: String): String =
            if (code == "KRW") "1" else Money.number(Money.quoteRate(trip.rateOf(code), code), 4)

        fun from(e: Expense) = ExpenseDraft(
            id = e.id,
            sortKey = e.sortKey,
            day = e.day,
            title = e.title,
            category = e.category,
            amountText = Money.number(kotlin.math.abs(e.amount), Currencies.get(e.currency).decimals),
            isRefund = e.amount < 0,
            currency = e.currency,
            rateText = if (e.currency == "KRW") "1" else Money.number(Money.quoteRate(e.rate, e.currency), 4),
            refundText = if (e.refund != 0.0) Money.number(e.refund, Currencies.get(e.currency).decimals) else "",
            payment = e.payment,
            shared = e.shared,
            paidBy = e.paidBy,
            memo = e.memo,
        )
    }
}

data class TripState(val trip: Trip, val expenses: List<Expense>)

class TripViewModel(private val repo: Repository, val tripId: Long) : ViewModel() {
    val state: StateFlow<TripState?> = combine(repo.trip(tripId), repo.expenses(tripId)) { t, e ->
        t?.let { TripState(it, e) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _draft = MutableStateFlow<ExpenseDraft?>(null)
    val draft = _draft.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    /** 새 지출: 오늘이 여행 기간이면 오늘 일차, 아니면 마지막 기록 일차 */
    fun newDraft(day: Int? = null) {
        val s = state.value ?: return
        val trip = s.trip
        val today = LocalDate.now().toEpochDay()
        val defaultDay = day ?: trip.startDate?.let { start ->
            val d = (today - start + 1).toInt()
            if (d >= 1 && (trip.dayCount() == null || d <= trip.dayCount()!!)) d else null
        } ?: s.expenses.lastOrNull()?.day ?: if (trip.startDate != null && today < trip.startDate) 0 else 1
        val last = s.expenses.maxByOrNull { it.sortKey }
        val code = last?.currency ?: trip.mainCurrency
        _draft.value = ExpenseDraft(
            day = defaultDay,
            currency = code,
            rateText = ExpenseDraft.rateText(trip, code),
            payment = last?.payment ?: Payment.CARD,
            shared = trip.members.size > 1 && (last?.shared ?: true),
        )
    }

    fun edit(expense: Expense) { _draft.value = ExpenseDraft.from(expense) }
    fun updateDraft(transform: (ExpenseDraft) -> ExpenseDraft) { _draft.value = _draft.value?.let(transform) }
    fun closeDraft() { _draft.value = null }

    fun saveDraft(keepOpen: Boolean = false) {
        val d = _draft.value ?: return
        if (!d.isValid) return
        viewModelScope.launch {
            repo.saveExpense(d.toExpense(tripId))
            // 기록한 환율을 여행 기본 환율로도 기억
            val trip = state.value?.trip
            val rate = d.krwPerUnit
            if (trip != null && rate != null && d.currency != "KRW" && trip.rates[d.currency] != rate) {
                repo.updateTrip(
                    trip.copy(
                        rates = trip.rates + (d.currency to rate),
                        currencies = if (d.currency in trip.currencies) trip.currencies else trip.currencies + d.currency,
                    )
                )
            }
            _draft.value = if (keepOpen) d.copy(id = 0, sortKey = null, title = "", amountText = "", refundText = "", memo = "", isRefund = false) else null
            _message.value = if (keepOpen) "저장했어요. 이어서 입력하세요" else null
        }
    }

    fun deleteDraftExpense() {
        val d = _draft.value ?: return
        viewModelScope.launch {
            if (d.id != 0L) repo.deleteExpense(d.id)
            _draft.value = null
        }
    }

    fun updateTrip(trip: Trip) = viewModelScope.launch { repo.updateTrip(trip) }

    fun exportCsv(onReady: (String) -> Unit) = viewModelScope.launch {
        runCatching { repo.exportCsv(tripId) }
            .onSuccess(onReady)
            .onFailure { _message.value = "내보내기 실패: ${it.message}" }
    }

    fun importCsv(bytes: ByteArray, replace: Boolean) = viewModelScope.launch {
        runCatching {
            val result = CsvCodec.parse(CsvCodec.decode(bytes))
            if (result.rows.isEmpty()) error("가져올 지출 내역이 없습니다.")
            repo.importIntoTrip(tripId, result, replace)
            result
        }.onSuccess {
            _message.value = "${it.rows.size}건을 ${if (replace) "새로 불러왔어요" else "추가했어요"}"
        }.onFailure { _message.value = "가져오기 실패: ${it.message}" }
    }

    fun fetchRates(onResult: (Map<String, Double>) -> Unit) = viewModelScope.launch {
        runCatching { repo.fetchLatestRates() }
            .onSuccess { onResult(it); _message.value = "최신 환율을 불러왔어요" }
            .onFailure { _message.value = "환율을 불러오지 못했어요 (인터넷 연결 확인)" }
    }

    fun applyLatestRates(rates: Map<String, Double>) = viewModelScope.launch {
        val trip = state.value?.trip ?: repo.trip(tripId).first() ?: return@launch
        val updated = trip.currencies.filter { it != "KRW" }.mapNotNull { c -> rates[c]?.let { c to it } }.toMap()
        repo.updateTrip(trip.copy(rates = trip.rates + updated))
    }
}
