package io.github.daioooor36.tripbook.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@Serializable
data class LedgerBackup(
    val version: Int = 1,
    val trips: List<Trip>,
    val expenses: List<Expense>,
) {
    fun withoutDeviceFiles(): LedgerBackup = copy(trips = trips.map { it.copy(coverImage = null) })

    fun validate() {
        require(version == 1) { "이 앱 버전에서 읽을 수 없는 백업이에요." }
        val tripIds = trips.map { it.id }.toSet()
        require(tripIds.size == trips.size && tripIds.all { it > 0 })
        require(expenses.map { it.id }.toSet().size == expenses.size)
        require(expenses.all { it.id > 0 && it.tripId in tripIds })
    }
}

internal object LedgerBackupCodec {
    const val CHUNK_BYTES = 384 * 1024
    const val MAX_CHUNKS = 20
    private const val MAX_JSON_BYTES = 128 * 1024 * 1024
    private val json = Json { encodeDefaults = true }

    fun encode(backup: LedgerBackup): List<ByteArray> {
        val payload = json.encodeToString(backup.withoutDeviceFiles()).encodeToByteArray()
        require(payload.size <= MAX_JSON_BYTES) { "백업 데이터가 너무 커요." }
        val compressed = ByteArrayOutputStream().apply {
            GZIPOutputStream(this).use { it.write(payload) }
        }.toByteArray()
        require(compressed.size <= CHUNK_BYTES * MAX_CHUNKS) { "백업 데이터가 너무 커요." }
        return (compressed.indices step CHUNK_BYTES).map { offset ->
            compressed.copyOfRange(offset, minOf(compressed.size, offset + CHUNK_BYTES))
        }
    }

    fun decode(chunks: List<ByteArray>): LedgerBackup {
        require(chunks.size in 1..MAX_CHUNKS && chunks.all { it.size in 1..CHUNK_BYTES })
        val compressed = ByteArrayOutputStream().apply { chunks.forEach { write(it) } }
        val payload = ByteArrayOutputStream()
        GZIPInputStream(compressed.toByteArray().inputStream()).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(payload.size() + count <= MAX_JSON_BYTES) { "백업 데이터가 너무 커요." }
                payload.write(buffer, 0, count)
            }
        }
        return json.decodeFromString<LedgerBackup>(payload.toByteArray().decodeToString())
            .withoutDeviceFiles()
            .also { it.validate() }
    }
}
