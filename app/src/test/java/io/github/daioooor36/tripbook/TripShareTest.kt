package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.SharedTransfer
import io.github.daioooor36.tripbook.data.SharedTrip
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TripShareTest {
    @Test
    fun shareExcludesPrivateExpensesAndMemosAndUsesSharedSettlement() {
        val trip = Trip(id = 1, name = "예제 여행", members = listOf("나", "동행자"))
        val shared = Expense(
            id = 1, tripId = trip.id, day = 1, title = "공동 식사", category = Category.FOOD,
            amount = 20_000.0, currency = "KRW", rate = 1.0, shared = true, memo = "비공개 메모",
        )
        val personal = shared.copy(id = 2, title = "개인 지출", shared = false, coPayers = listOf(0, 1))
        val single = shared.copy(id = 3, title = "한 사람만 부담", participants = listOf(0))

        val snapshot = SharedTrip.from(trip, listOf(shared, personal, single))
        assertEquals(listOf("공동 식사"), snapshot.expenses.map { it.title })
        assertEquals(listOf(SharedTransfer("동행자", "나", 10_000)), snapshot.transfers)
        assertEquals(20_000L, snapshot.netKrw)
        assertFalse(Json.encodeToString(snapshot).contains("비공개 메모"))
    }
}
