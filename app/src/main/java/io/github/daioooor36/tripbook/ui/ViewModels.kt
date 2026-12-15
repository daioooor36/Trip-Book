package io.github.daioooor36.tripbook.ui

import android.content.SharedPreferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Repository
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.LedgerImporter
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Payment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs

data class TripCard(val trip: Trip, val totalKrw: Long, val count: Int)

/**
 * '나'를 골라야 하는 가져오기. 트리플 CSV에는 '나' 대신 실제 이름(예: 민지)이 적혀 있어서
 * 누가 나인지 알아야 '내 비용만 보기'와 정산이 맞는다.
 */
data class PendingImport(
    val parsed: List<LedgerImporter.Parsed>,
    /** 고를 이름 (많이 나온 순) */
    val people: List<String>,
    /** 기존 여행에 가져올 때만: 바꾸기 여부 */
    val replace: Boolean = false,
)

/** CSV 사람 이름 중 '나'가 없으면 물어봐야 한다 */
private fun needsMe(parsed: List<LedgerImporter.Parsed>, selfName: String = "나"): List<String>? {
    val people = parsed.flatMap { it.result.people }.groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }
    return if (people.isEmpty() || "나" in people || selfName in people) null else people
}

/** 파일을 읽는 함수 (이름, 바이트). UI에서 Uri로 만들어 넘기고, 실제 읽기는 IO 스레드에서 한다 */
typealias FileSource = () -> Pair<String, ByteArray>

private fun Throwable.userMessage(): String = when (this) {
    is LedgerImporter.ImportException -> message.orEmpty()
    is IllegalArgumentException, is IllegalStateException -> message ?: "알 수 없는 오류"
    is OutOfMemoryError -> "파일이 너무 커요"
    else -> message ?: javaClass.simpleName
}

class HomeViewModel(
    private val repo: Repository,
    private val homePreferences: SharedPreferences,
) : ViewModel() {
    private val tripOrder = MutableStateFlow(
        homePreferences.getString("trip_order", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
    )

    val trips: StateFlow<List<TripCard>?> = combine(repo.trips, repo.allExpenses, tripOrder) { trips, expenses, order ->
        val byTrip = expenses.groupBy { it.tripId }
        val positions = order.withIndex().associate { it.value to it.index }
        // 새 여행은 기존 날짜 정렬을 유지하면서 수동으로 정렬한 여행보다 앞에 놓는다.
        trips.sortedBy { positions[it.id] ?: -1 }
            .map { t -> byTrip[t.id].orEmpty().let { TripCard(t, it.sumOf { e -> e.krw }, it.size) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun saveTripOrder(ids: List<Long>) {
        homePreferences.edit().putString("trip_order", ids.joinToString(",")).apply()
        tripOrder.value = ids
    }

    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    /** 진행 중인 작업 설명. null이 아니면 화면에 프로그레스를 띄운다 */
    private val _busy = MutableStateFlow<String?>(null)
    val busy = _busy.asStateFlow()

    fun saveTrip(trip: Trip, onCreated: (Long) -> Unit = {}) = viewModelScope.launch {
        if (trip.id == 0L) onCreated(repo.createTrip(trip)) else repo.updateTrip(trip)
    }

    fun deleteTrip(trip: Trip, deleteCover: (String?) -> Unit) = viewModelScope.launch {
        repo.deleteTrip(trip)
        if (trip.id in tripOrder.value) saveTripOrder(tripOrder.value - trip.id)
        withContext(Dispatchers.IO) { deleteCover(trip.coverImage) }
    }

    private val _pending = MutableStateFlow<PendingImport?>(null)
    val pending = _pending.asStateFlow()
    private var pendingOnCreated: (Long) -> Unit = {}

    /** 파일 여러 개를 한 번에 가져온다 (파일마다, 엑셀은 시트마다 여행 하나) */
    fun importFiles(sources: List<FileSource>, onCreated: (Long) -> Unit) = viewModelScope.launch {
        if (sources.isEmpty()) return@launch
        _busy.value = "파일을 읽는 중…"
        try {
            val parsed = withContext(Dispatchers.IO) {
                sources.flatMapIndexed { i, source ->
                    val (name, bytes) = source()
                    _busy.value = if (sources.size > 1) "가계부를 분석하는 중… (${i + 1}/${sources.size})" else "가계부를 분석하는 중…"
                    LedgerImporter.parseFile(name, bytes)
                }
            }
            val people = needsMe(parsed)
            if (people != null) {
                pendingOnCreated = onCreated
                _pending.value = PendingImport(parsed, people)
            } else create(parsed, null, onCreated)
        } catch (t: Throwable) {
            _message.value = "가져오기 실패: ${t.userMessage()}"
        } finally {
            _busy.value = null
        }
    }

    fun cancelPending() { _pending.value = null }

    fun confirmPending(me: String) = viewModelScope.launch {
        val p = _pending.value ?: return@launch
        _pending.value = null
        create(p.parsed, me, pendingOnCreated)
    }

    private suspend fun create(parsed: List<LedgerImporter.Parsed>, me: String?, onCreated: (Long) -> Unit) {
        _busy.value = "여행 ${parsed.size}개를 만드는 중…"
        try {
            val ids = repo.importAsNewTrips(parsed, me)
            val rows = parsed.sumOf { it.result.rows.size }
            val skipped = parsed.sumOf { it.result.skipped }
            _message.value = buildString {
                append(if (parsed.size > 1) "여행 ${parsed.size}개, 지출 ${rows}건을 가져왔어요" else "지출 ${rows}건을 가져왔어요")
                if (skipped > 0) append(" (합계·빈 행 ${skipped}줄 제외)")
            }
            if (ids.size == 1) onCreated(ids.first())
        } catch (t: Throwable) {
            _message.value = "가져오기 실패: ${t.userMessage()}"
        } finally {
            _busy.value = null
        }
    }
}

/** 지출 입력 폼 상태. 접기/펼치기로 화면 배치가 바뀌어도 입력 중인 내용이 유지되도록 ViewModel에 둔다. */
data class ExpenseDraft(
    val id: Long = 0,
    val sortKey: Long? = null,
    val day: Int,
    val title: String = "",
    val category: Category = Category.FOOD,
    /** 키패드로 입력한 숫자 (쉼표 없음, 예: "2420", "12.5") */
    val amountText: String = "",
    val isRefund: Boolean = false,
    val currency: String,
    /** 표기 단위 기준 환율 (100엔 = 840원 → "840") */
    val rateText: String,
    val refundText: String = "",
    val payment: Payment = Payment.CARD,
    /** 결제한 사람 (보통 한 명, 나눠 결제했으면 여러 명) */
    val payers: Set<Int> = setOf(0),
    /** 함께 부담하는 사람 (결제자 혼자면 개인 지출) */
    val participants: Set<Int> = setOf(0),
    val memo: String = "",
    val place: String = "",
) {
    val amount: Double? get() = Money.parse(amountText)?.let { if (isRefund) -abs(it) else abs(it) }
    val krwPerUnit: Double? get() = if (currency == "KRW") 1.0 else Money.parse(rateText)?.div(Currencies.get(currency).quoteUnit)
    val isValid: Boolean
        get() = amount != null && amount != 0.0 && (krwPerUnit ?: 0.0) > 0 && participants.isNotEmpty() && payers.isNotEmpty()

    /** 결제한 사람 한 명이 혼자 부담하면 개인 지출 */
    val isPersonal: Boolean get() = participants.size == 1 && payers == participants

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
        shared = !isPersonal,
        paidBy = payers.minOrNull() ?: 0,
        coPayers = if (payers.size > 1) payers.sorted() else emptyList(),
        place = place.trim(),
        // 나눌 사람은 항상 명시적으로 저장 (나중에 동행자가 늘어도 이 지출의 분담은 그대로)
        participants = if (isPersonal) emptyList() else participants.sorted(),
        memo = memo.trim(),
        sortKey = sortKey ?: System.currentTimeMillis(),
    )

    companion object {
        fun rateText(trip: Trip, code: String): String =
            if (code == "KRW") "1" else plain(Money.quoteRate(trip.rateOf(code), code))

        /** 키패드용 숫자 문자열 (쉼표 없이, 불필요한 0 제거) */
        fun plain(v: Double): String =
            java.math.BigDecimal(v.toString()).stripTrailingZeros().toPlainString()

        fun from(e: Expense, memberCount: Int) = ExpenseDraft(
            id = e.id,
            sortKey = e.sortKey,
            day = e.day,
            title = e.title,
            category = e.category,
            amountText = plain(abs(e.amount)),
            isRefund = e.amount < 0,
            currency = e.currency,
            rateText = if (e.currency == "KRW") "1" else plain(Money.quoteRate(e.rate, e.currency)),
            refundText = if (e.refund != 0.0) plain(e.refund) else "",
            payment = e.payment,
            payers = e.payersOf(memberCount).toSet(),
            participants = e.splitAmong(memberCount).toSet(),
            memo = e.memo,
            place = e.place,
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

    private val _busy = MutableStateFlow<String?>(null)
    val busy = _busy.asStateFlow()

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
        val n = trip.members.size
        val payer = (last?.paidBy ?: 0).coerceIn(0, n - 1)
        _draft.value = ExpenseDraft(
            day = defaultDay,
            currency = code,
            rateText = ExpenseDraft.rateText(trip, code),
            payment = last?.payment ?: Payment.CARD,
            payers = setOf(payer),
            // 트리플처럼 기본은 전원이 함께 부담
            participants = (0 until n).toSet(),
        )
    }

    fun edit(expense: Expense) {
        val n = state.value?.trip?.members?.size ?: 1
        _draft.value = ExpenseDraft.from(expense, n)
    }

    fun updateDraft(transform: (ExpenseDraft) -> ExpenseDraft) { _draft.value = _draft.value?.let(transform) }
    fun closeDraft() { _draft.value = null }

    fun saveDraft(keepOpen: Boolean = false) {
        val d = _draft.value ?: return
        if (!d.isValid) return
        viewModelScope.launch {
            repo.saveExpense(d.toExpense(tripId))
            // 기록한 환율을 여행 기본 환율로도 기억
            val trip = repo.tripOnce(tripId)
            val rate = d.krwPerUnit
            if (trip != null && rate != null && d.currency != "KRW" && trip.rates[d.currency] != rate) {
                repo.updateTrip(
                    trip.copy(
                        rates = trip.rates + (d.currency to rate),
                        currencies = if (d.currency in trip.currencies) trip.currencies else trip.currencies + d.currency,
                    )
                )
            }
            _draft.value = if (keepOpen) d.copy(id = 0, sortKey = null, title = "", amountText = "", refundText = "", memo = "", place = "", isRefund = false) else null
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

    /** 지출 입력 중 동행자 추가 → 결제자/나눌 사람에 바로 선택 가능 */
    fun addMember(name: String, selectInDraft: Boolean = true) = viewModelScope.launch {
        val index = repo.addMember(tripId, name) ?: return@launch
        if (selectInDraft) updateDraft { it.copy(participants = it.participants + index) }
    }

    fun removeMember(index: Int, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.removeMember(tripId, index)
        if (!ok) _message.value = "결제한 지출이 있는 동행자는 삭제할 수 없어요. 결제자를 먼저 바꿔 주세요."
        onResult(ok)
    }

    fun updateTrip(trip: Trip) = viewModelScope.launch { repo.updateTrip(trip) }

    fun exportCsv(write: (String) -> Unit) = viewModelScope.launch {
        _busy.value = "CSV로 내보내는 중…"
        try {
            val csv = repo.exportCsv(tripId)
            withContext(Dispatchers.IO) { write(csv) }
            _message.value = "CSV로 내보냈어요"
        } catch (t: Throwable) {
            _message.value = "내보내기 실패: ${t.userMessage()}"
        } finally {
            _busy.value = null
        }
    }

    private val _pending = MutableStateFlow<PendingImport?>(null)
    val pending = _pending.asStateFlow()

    fun importFile(source: FileSource, replace: Boolean) = viewModelScope.launch {
        _busy.value = "파일을 읽는 중…"
        try {
            val parsed = withContext(Dispatchers.IO) {
                val (name, bytes) = source()
                _busy.value = "가계부를 분석하는 중…"
                LedgerImporter.parseFile(name, bytes)
            }
            val self = repo.tripOnce(tripId)?.members?.firstOrNull() ?: "나"
            val people = needsMe(parsed, self)
            if (people != null) _pending.value = PendingImport(parsed, people, replace)
            else store(parsed, null, replace)
        } catch (t: Throwable) {
            _message.value = "가져오기 실패: ${t.userMessage()}"
        } finally {
            _busy.value = null
        }
    }

    fun cancelPending() { _pending.value = null }

    fun confirmPending(me: String) = viewModelScope.launch {
        val p = _pending.value ?: return@launch
        _pending.value = null
        store(p.parsed, me, p.replace)
    }

    private suspend fun store(parsed: List<LedgerImporter.Parsed>, me: String?, replace: Boolean) {
        _busy.value = "저장하는 중…"
        try {
            val result = LedgerImporter.merge(parsed)
            repo.importIntoTrip(tripId, result, replace, me)
            _message.value = "${result.rows.size}건을 ${if (replace) "새로 불러왔어요" else "추가했어요"}" +
                if (result.skipped > 0) " (합계·빈 행 ${result.skipped}줄 제외)" else ""
        } catch (t: Throwable) {
            _message.value = "가져오기 실패: ${t.userMessage()}"
        } finally {
            _busy.value = null
        }
    }

    fun fetchRates(onResult: (Map<String, Double>) -> Unit) = viewModelScope.launch {
        _busy.value = "최신 환율을 불러오는 중…"
        runCatching { repo.fetchLatestRates() }
            .onSuccess { onResult(it); _message.value = "최신 환율을 불러왔어요" }
            .onFailure { _message.value = "환율을 불러오지 못했어요 (인터넷 연결 확인)" }
        _busy.value = null
    }

    fun applyLatestRates(rates: Map<String, Double>) = viewModelScope.launch {
        val trip = repo.tripOnce(tripId) ?: repo.trip(tripId).first() ?: return@launch
        val updated = trip.currencies.filter { it != "KRW" }.mapNotNull { c -> rates[c]?.let { c to it } }.toMap()
        repo.updateTrip(trip.copy(rates = trip.rates + updated))
    }
}
