package io.github.daioooor36.tripbook.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import io.github.daioooor36.tripbook.domain.Settler
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Date
import java.util.UUID

private const val LINK_DURATION_MILLIS = 7L * 24 * 60 * 60 * 1000

@Serializable
internal data class SharedExpense(
    val day: Int,
    val title: String,
    val category: String,
    val currency: String,
    val amount: Double,
    val refund: Double,
    val netKrw: Long,
)

@Serializable
internal data class SharedTransfer(val from: String, val to: String, val krw: Long)

@Serializable
internal data class SharedTrip(
    val name: String,
    val expenses: List<SharedExpense>,
    val transfers: List<SharedTransfer>,
    val netKrw: Long,
) {
    companion object {
        fun from(trip: Trip, expenses: List<Expense>): SharedTrip {
            val shared = expenses.filter { it.shared && !it.isPersonal(trip.members.size) }
            val settlement = Settler.settle(trip.members, shared)
            check(settlement.verified) { "정산을 확인한 후 공유해 주세요." }
            return SharedTrip(
                name = trip.name,
                expenses = shared.map {
                    SharedExpense(it.day, it.title, it.category.label, it.currency, it.amount, it.refund, it.netKrw)
                },
                transfers = settlement.transfers.map {
                    SharedTransfer(trip.members[it.from], trip.members[it.to], it.amount)
                },
                netKrw = settlement.sharedTotal,
            )
        }
    }
}

data class TripShareLink(val token: String, val expiresAt: Date) {
    fun url(projectId: String) = "https://$projectId.web.app/share.html#$token"
}

class TripShare(private val database: FirebaseFirestore) {
    private fun links(user: FirebaseUser, trip: Trip) =
        database.collection("tripShareOwners").document(user.uid)
            .collection("trips").document("${trip.id}-${trip.createdAt}")

    suspend fun status(user: FirebaseUser, trip: Trip): TripShareLink? {
        val snapshot = links(user, trip).get(Source.SERVER).await()
        val token = snapshot.getString("token") ?: return null
        val expires = snapshot.getTimestamp("expiresAt")?.toDate() ?: return null
        return TripShareLink(token, expires)
    }

    suspend fun publish(user: FirebaseUser, trip: Trip, expenses: List<Expense>): TripShareLink {
        val content = Json.encodeToString(SharedTrip.from(trip, expenses))
        require(content.encodeToByteArray().size < 600_000) { "웹에서 공유하기에 지출 내역이 너무 커요." }
        val expires = Date(System.currentTimeMillis() + LINK_DURATION_MILLIS)
        val privateLink = links(user, trip)
        val shares = database.collection("tripShares")
        val generated = UUID.randomUUID().toString()
        return database.runTransaction { tx ->
            val previous = tx.get(privateLink)
            val previousToken = previous.getString("token")
            val token = previousToken?.takeIf { previous.getTimestamp("expiresAt")?.toDate()?.after(Date()) == true }
                ?: generated
            if (previousToken != null && previousToken != token) tx.delete(shares.document(previousToken))
            tx.set(shares.document(token), mapOf(
                "owner" to user.uid, "expiresAt" to Timestamp(expires),
                "payload" to content, "schema" to 1,
            ))
            tx.set(privateLink, mapOf("token" to token, "expiresAt" to Timestamp(expires)))
            TripShareLink(token, expires)
        }.await()
    }

    suspend fun revoke(user: FirebaseUser, trip: Trip) {
        val privateLink = links(user, trip)
        database.runTransaction { tx ->
            val token = tx.get(privateLink).getString("token")
            if (token != null) tx.delete(database.collection("tripShares").document(token))
            tx.delete(privateLink)
        }.await()
    }
}
