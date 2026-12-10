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

    @Transaction
    suspend fun insertTripWithExpenses(trip: Trip, expenses: List<Expense>): Long {
        val id = insert(trip)
        insertAll(expenses.map { it.copy(tripId = id) })
        return id
    }

    @Transaction
    suspend fun replaceTrip(trip: Trip, expenses: List<Expense>, replace: Boolean) {
        update(trip)
        if (replace) clearExpenses(trip.id)
        insertAll(expenses.map { it.copy(tripId = trip.id) })
    }
}

@androidx.room.Database(entities = [Trip::class, Expense::class], version = 1, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "tripbook.db").build()
    }
}
