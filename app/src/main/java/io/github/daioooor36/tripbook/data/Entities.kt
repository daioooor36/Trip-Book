package io.github.daioooor36.tripbook.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Payment
import java.time.LocalDate
import kotlin.math.roundToLong

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** LocalDate.toEpochDay(), 1일차 날짜 */
    val startDate: Long? = null,
    val endDate: Long? = null,
    /** 사용하는 통화 (첫 번째가 현지 기본 통화) */
    val currencies: List<String> = listOf("KRW"),
    /** 통화별 1단위당 원화 환율 */
    val rates: Map<String, Double> = emptyMap(),
    /** 동행자. 0번은 항상 '나' */
    val members: List<String> = listOf("나"),
    val createdAt: Long = System.currentTimeMillis(),
) {
    val mainCurrency: String get() = currencies.firstOrNull { it != "KRW" } ?: "KRW"

    fun rateOf(code: String): Double =
        if (code == "KRW") 1.0 else rates[code] ?: Currencies.get(code).defaultKrw

    fun start(): LocalDate? = startDate?.let(LocalDate::ofEpochDay)
    fun end(): LocalDate? = endDate?.let(LocalDate::ofEpochDay)

    /** 여행 일수 (날짜가 없으면 null) */
    fun dayCount(): Int? {
        val s = startDate ?: return null
        val e = endDate ?: return null
        return (e - s + 1).toInt().coerceAtLeast(1)
    }

    fun dateOfDay(day: Int): LocalDate? = if (day <= 0) null else start()?.plusDays((day - 1).toLong())
}

@Entity(
    tableName = "expenses",
    foreignKeys = [ForeignKey(
        entity = Trip::class,
        parentColumns = ["id"],
        childColumns = ["tripId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("tripId")],
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val tripId: Long,
    /** 0 = 여행준비, 1.. = n일차 */
    val day: Int,
    val title: String,
    val category: Category,
    /** 결제 통화 기준 금액. 반품/환불은 음수 */
    val amount: Double,
    val currency: String,
    /** 1단위당 원화 (기록 당시 환율) */
    val rate: Double,
    /** 면세 환급액 (결제 통화 기준) */
    val refund: Double = 0.0,
    val payment: Payment = Payment.CARD,
    /** 공동경비 여부 (1/N 정산 대상) */
    val shared: Boolean = false,
    /** 결제한 사람 (Trip.members 인덱스) */
    val paidBy: Int = 0,
    val memo: String = "",
    val sortKey: Long = System.currentTimeMillis(),
) {
    /** 결산액 = 금액 - 환급액 */
    val net: Double get() = amount - refund
    val krw: Long get() = (amount * rate).roundToLong()
    val refundKrw: Long get() = (refund * rate).roundToLong()
    val netKrw: Long get() = krw - refundKrw
}
