package io.github.daioooor36.tripbook.data

import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

data class CloudBackupInfo(val revision: String, val timeMillis: Long?)

class CloudBackup(
    private val database: FirebaseFirestore,
    private val repository: Repository,
) {
    private fun document(user: FirebaseUser) =
        database.collection("ledgerBackups").document(user.uid)

    private fun DocumentSnapshot.info(): CloudBackupInfo? = getString("revision")?.let {
        CloudBackupInfo(it, getTimestamp("savedAt")?.toDate()?.time)
    }

    suspend fun status(user: FirebaseUser): CloudBackupInfo? = document(user).get(Source.SERVER).await().info()

    suspend fun save(user: FirebaseUser, expected: CloudBackupInfo?): CloudBackupInfo {
        val snapshot = repository.backupSnapshot()
        check(snapshot.trips.isNotEmpty()) { "백업할 여행이 없어요." }
        val chunks = withContext(Dispatchers.Default) { LedgerBackupCodec.encode(snapshot) }
        val revision = UUID.randomUUID().toString()
        val doc = document(user)
        database.runTransaction { transaction ->
            val current = transaction.get(doc)
            check(current.getString("revision") == expected?.revision) {
                "다른 기기에서 백업이 변경됐어요. 백업 상태를 다시 확인해 주세요."
            }
            val previousCount = current.getLong("chunks")?.toInt() ?: 0
            check(previousCount in 0..LedgerBackupCodec.MAX_CHUNKS)
            val collection = doc.collection("parts")
            chunks.forEachIndexed { index, bytes ->
                transaction.set(collection.document(index.toString()), mapOf(
                    "revision" to revision,
                    "payload" to Blob.fromBytes(bytes),
                ))
            }
            for (index in chunks.size until previousCount) {
                transaction.delete(collection.document(index.toString()))
            }
            transaction.set(doc, mapOf(
                "revision" to revision,
                "chunks" to chunks.size,
                "savedAt" to FieldValue.serverTimestamp(),
            ))
        }.await()
        return CloudBackupInfo(revision, null)
    }

    suspend fun restore(user: FirebaseUser, expected: CloudBackupInfo) {
        val doc = document(user)
        val bytes = database.runTransaction { transaction ->
            val header = transaction.get(doc)
            check(header.getString("revision") == expected.revision) {
                "백업이 변경됐어요. 백업 상태를 다시 확인해 주세요."
            }
            val count = header.getLong("chunks")?.toInt() ?: 0
            check(count in 1..LedgerBackupCodec.MAX_CHUNKS)
            List(count) { index ->
                val part = transaction.get(doc.collection("parts").document(index.toString()))
                check(part.getString("revision") == expected.revision)
                checkNotNull(part.getBlob("payload")).toBytes()
            }
        }.await()
        val snapshot = withContext(Dispatchers.Default) { LedgerBackupCodec.decode(bytes) }
        repository.restoreBackup(snapshot)
    }
}
