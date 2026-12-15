package io.github.daioooor36.tripbook

import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.LedgerBackup
import io.github.daioooor36.tripbook.data.LedgerBackupCodec
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Payment
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerBackupTest {
    private val trip = Trip(
        id = 18, name = "가상 여행", startDate = 20700, endDate = 20703,
        currencies = listOf("JPY", "KRW"), rates = mapOf("JPY" to 9.31),
        members = listOf("나", "동행자 A", "동행자 B"), coverImage = "local.jpg",
    )
    private val expense = Expense(
        id = 52, tripId = trip.id, day = 2, title = "예제 환불", category = Category.FOOD,
        amount = -555.5, currency = "JPY", rate = 9.3125, refund = 13.0,
        payment = Payment.CARD, shared = true, paidBy = 1, memo = "개인 메모",
        participants = listOf(0, 2), coPayers = listOf(1, 2), place = "예제 장소",
    )

    @Test
    fun roundTripPreservesFinancialDataAndParticipantIndices() {
        val original = LedgerBackup(trips = listOf(trip), expenses = listOf(expense))
        val restored = LedgerBackupCodec.decode(LedgerBackupCodec.encode(original))

        assertEquals(listOf(trip.copy(coverImage = null)), restored.trips)
        assertEquals(listOf(expense), restored.expenses)
        assertEquals(expense.netKrw, restored.expenses.single().netKrw)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsExpensesThatReferenceMissingTrips() {
        val invalid = LedgerBackup(trips = emptyList(), expenses = listOf(expense))
        LedgerBackupCodec.decode(LedgerBackupCodec.encode(invalid))
    }
}
