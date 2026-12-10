package io.github.daioooor36.tripbook.data

import io.github.daioooor36.tripbook.domain.CsvCodec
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

    suspend fun createTrip(trip: Trip): Long = dao.insert(trip)
    suspend fun updateTrip(trip: Trip) = dao.update(trip)
    suspend fun deleteTrip(trip: Trip) = dao.delete(trip)
    suspend fun saveExpense(expense: Expense) = dao.upsert(expense)
    suspend fun deleteExpense(id: Long) = dao.deleteExpense(id)

    suspend fun exportCsv(tripId: Long): String {
        val trip = dao.tripOnce(tripId) ?: error("여행을 찾을 수 없습니다")
        return CsvCodec.export(trip, dao.expensesOnce(tripId))
    }

    /** CSV로 새 여행 만들기 */
    suspend fun importAsNewTrip(name: String, result: CsvCodec.Result): Long {
        val members = (listOf("나") + result.payers).distinct()
        val currencies = result.currencies.ifEmpty { listOf("KRW") }.let { if ("KRW" in it) it else it + "KRW" }
        val trip = Trip(
            name = name,
            currencies = currencies,
            rates = result.rates,
            members = members,
        )
        val expenses = CsvCodec.toExpenses(result.rows, 0, members, System.currentTimeMillis())
        return dao.insertTripWithExpenses(trip, expenses)
    }

    /** 기존 여행에 CSV 가져오기 (추가 또는 교체) */
    suspend fun importIntoTrip(tripId: Long, result: CsvCodec.Result, replace: Boolean) {
        val trip = dao.tripOnce(tripId) ?: return
        val members = (trip.members + result.payers).distinct()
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
