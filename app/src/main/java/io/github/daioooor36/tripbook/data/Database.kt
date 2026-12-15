package io.github.daioooor36.tripbook.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

class Converters {
    @TypeConverter
    fun listToString(list: List<String>): String = list.joinToString("\n")

    @TypeConverter
    fun stringToList(s: String): List<String> = if (s.isEmpty()) emptyList() else s.split("\n")

    @TypeConverter
    fun intListToString(list: List<Int>): String = list.joinToString(",")

    @TypeConverter
    fun stringToIntList(s: String): List<Int> = if (s.isBlank()) emptyList() else s.split(",").mapNotNull { it.trim().toIntOrNull() }

    @TypeConverter
    fun mapToString(map: Map<String, Double>): String =
        map.entries.joinToString(";") { "${it.key}=${it.value}" }

    @TypeConverter
    fun stringToMap(s: String): Map<String, Double> =
        s.split(";").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to (part.substring(i + 1).toDoubleOrNull() ?: return@mapNotNull null)
        }.toMap()
}

@Dao
interface TripDao {
    @Query("SELECT * FROM trips ORDER BY COALESCE(startDate, 0) DESC, createdAt DESC")
    fun trips(): Flow<List<Trip>>

    @Query("SELECT * FROM trips WHERE id = :id")
    fun trip(id: Long): Flow<Trip?>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun tripOnce(id: Long): Trip?

    @Query("SELECT * FROM trips ORDER BY id")
    suspend fun tripsOnce(): List<Trip>

    @Query("SELECT * FROM expenses ORDER BY id")
    suspend fun allExpensesOnce(): List<Expense>

    @Query("SELECT EXISTS(SELECT 1 FROM trips)")
    suspend fun hasTrips(): Boolean

    @Insert
    suspend fun insertTrips(trips: List<Trip>)

    @Transaction
    suspend fun backupSnapshot(): LedgerBackup =
        LedgerBackup(trips = tripsOnce(), expenses = allExpensesOnce())

    @Transaction
    suspend fun restoreBackup(backup: LedgerBackup) {
        check(!hasTrips()) { "여행이 없는 기기에서만 백업을 복원할 수 있어요." }
        insertTrips(backup.trips)
        insertAll(backup.expenses)
    }

    @Insert
    suspend fun insert(trip: Trip): Long

    @Update
    suspend fun update(trip: Trip)

    @Delete
    suspend fun delete(trip: Trip)

    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY day, sortKey, id")
    fun expenses(tripId: Long): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE tripId = :tripId ORDER BY day, sortKey, id")
    suspend fun expensesOnce(tripId: Long): List<Expense>

    @Query("SELECT * FROM expenses")
    fun allExpenses(): Flow<List<Expense>>

    @Upsert
    suspend fun upsert(expense: Expense)

    @Insert
    suspend fun insertAll(expenses: List<Expense>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpense(id: Long)

    @Query("DELETE FROM expenses WHERE tripId = :tripId")
    suspend fun clearExpenses(tripId: Long)

    @Update
    suspend fun updateExpenses(expenses: List<Expense>)

    /** 동행자 삭제: 이후 순번을 한 칸씩 당기고, 나눌 사람 목록에서 뺀다. 결제자로 기록된 지출이 있으면 삭제하지 않는다. */
    @Transaction
    suspend fun removeMember(tripId: Long, index: Int): Boolean {
        val trip = tripOnce(tripId) ?: return false
        if (index <= 0 || index >= trip.members.size) return false
        val expenses = expensesOnce(tripId)
        if (expenses.any { it.paidBy == index || index in it.coPayers }) return false
        fun shift(i: Int) = if (i > index) i - 1 else i
        updateExpenses(expenses.map { e ->
            e.copy(
                paidBy = shift(e.paidBy),
                participants = e.participants.filter { it != index }.map(::shift),
                coPayers = e.coPayers.map(::shift),
            )
        })
        update(trip.copy(members = trip.members.filterIndexed { i, _ -> i != index }))
        return true
    }

    @Transaction
    suspend fun insertTripWithExpenses(trip: Trip, expenses: List<Expense>): Long {
        val id = insert(trip)
        insertAll(expenses.map { it.copy(tripId = id) })
        return id
    }

    /**
     * 여행 정보 저장. 동행자가 늘어나면, '전원'으로 나눈(참여자 목록이 빈) 기존 지출을 그때의 동행자로 고정해
     * 나중에 합류한 사람이 과거 지출을 떠안지 않게 한다.
     */
    @Transaction
    suspend fun updateTripKeepingSplits(trip: Trip) {
        val old = tripOnce(trip.id)
        if (old != null && trip.members.size > old.members.size) {
            val everyone = (0 until old.members.size).toList()
            val frozen = expensesOnce(trip.id).filter { it.shared && it.participants.isEmpty() }
                .map { it.copy(participants = everyone) }
            if (frozen.isNotEmpty()) updateExpenses(frozen)
        }
        update(trip)
    }

    @Transaction
    suspend fun replaceTrip(trip: Trip, expenses: List<Expense>, replace: Boolean) {
        if (replace) update(trip) else updateTripKeepingSplits(trip)
        if (replace) clearExpenses(trip.id)
        insertAll(expenses.map { it.copy(tripId = trip.id) })
    }
}

/** v1 → v2: 지출별 나눌 사람(participants), 여러 결제자(coPayers), 장소(place), 여행 썸네일(coverImage) */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE expenses ADD COLUMN participants TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE expenses ADD COLUMN coPayers TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE expenses ADD COLUMN place TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE trips ADD COLUMN coverImage TEXT DEFAULT NULL")
    }
}

@androidx.room.Database(entities = [Trip::class, Expense::class], version = 2, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tripbook.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
