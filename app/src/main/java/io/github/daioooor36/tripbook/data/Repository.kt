package io.github.daioooor36.tripbook.data

import io.github.daioooor36.tripbook.domain.CsvCodec
import io.github.daioooor36.tripbook.domain.LedgerImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class Repository(private val dao: TripDao) {
    val trips = dao.trips()
    val allExpenses = dao.allExpenses()

    fun trip(id: Long) = dao.trip(id)
    fun expenses(tripId: Long) = dao.expenses(tripId)

    suspend fun tripOnce(id: Long) = dao.tripOnce(id)
    suspend fun backupSnapshot() = dao.backupSnapshot()
    suspend fun restoreBackup(backup: LedgerBackup) = dao.restoreBackup(backup)
    suspend fun createTrip(trip: Trip): Long = dao.insert(trip)
    suspend fun updateTrip(trip: Trip) = dao.updateTripKeepingSplits(trip)
    suspend fun deleteTrip(trip: Trip) = dao.delete(trip)
    suspend fun saveExpense(expense: Expense) = dao.upsert(expense)
    suspend fun deleteExpense(id: Long) = dao.deleteExpense(id)

    /** 동행자 추가. 새 순번을 돌려준다 */
    suspend fun addMember(tripId: Long, name: String): Int? {
        val trip = dao.tripOnce(tripId) ?: return null
        val clean = name.trim()
        if (clean.isEmpty()) return null
        trip.members.indexOf(clean).takeIf { it >= 0 }?.let { return it }
        dao.updateTripKeepingSplits(trip.copy(members = trip.members + clean))
        return trip.members.size
    }

    /** 동행자 삭제. 결제자로 기록된 지출이 있으면 false */
    suspend fun removeMember(tripId: Long, index: Int): Boolean = dao.removeMember(tripId, index)

    suspend fun exportCsv(tripId: Long): String = withContext(Dispatchers.IO) {
        val trip = dao.tripOnce(tripId) ?: error("여행을 찾을 수 없습니다")
        CsvCodec.export(trip, dao.expensesOnce(tripId))
    }

    /**
     * 파일의 표마다 새 여행을 만든다. me = CSV에서 '나'에 해당하는 이름 (없으면 '나').
     * 만든 여행 id 목록을 돌려준다
     */
    suspend fun importAsNewTrips(parsed: List<LedgerImporter.Parsed>, me: String?): List<Long> =
        parsed.map { importAsNewTrip(it, me) }

    private suspend fun importAsNewTrip(p: LedgerImporter.Parsed, me: String?): Long {
        val result = p.result
        val self = me?.takeIf { it in result.people } ?: "나"
        val members = (listOf(self) + result.people).distinct()
        val currencies = result.currencies.ifEmpty { listOf("KRW") }.let { if ("KRW" in it) it else it + "KRW" }
        val trip = Trip(
            name = p.name,
            startDate = p.startDate,
            endDate = p.endDate,
            currencies = currencies,
            rates = result.rates,
            members = members,
        )
        val expenses = CsvCodec.toExpenses(result.rows, 0, members, System.currentTimeMillis())
        return dao.insertTripWithExpenses(trip, expenses)
    }

    /** 기존 여행에 가져오기 (추가 또는 교체) */
    suspend fun importIntoTrip(tripId: Long, parsed: CsvCodec.Result, replace: Boolean, me: String?) {
        val trip = dao.tripOnce(tripId) ?: return
        // CSV의 '나'(예: 민지)를 이 여행의 0번 동행자 이름으로 맞춘다
        val result = if (me != null) parsed.renamePerson(me, trip.members.first()) else parsed
        val members = (trip.members + result.people).distinct()
        val currencies = (trip.currencies + result.currencies).distinct()
        val updated = trip.copy(
            members = members,
            currencies = currencies,
            rates = trip.rates + result.rates.filterKeys { it !in trip.rates },
        )
        val expenses = CsvCodec.toExpenses(result.rows, tripId, members, System.currentTimeMillis())
        dao.replaceTrip(updated, expenses, replace)
    }

    /** 무료 공개 환율 API에서 최신 환율(1단위당 원화)을 받아온다. 개인 정보는 보내지 않는다. */
    suspend fun fetchLatestRates(): Map<String, Double> = withContext(Dispatchers.IO) {
        val conn = URL("https://open.er-api.com/v6/latest/KRW").openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        try {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val rates = JSONObject(body).getJSONObject("rates")
            buildMap {
                for (key in rates.keys()) {
                    val perKrw = rates.getDouble(key)
                    if (perKrw > 0) put(key, 1.0 / perKrw)
                }
            }
        } finally {
            conn.disconnect()
        }
    }
}
