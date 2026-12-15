package io.github.daioooor36.tripbook.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Exact
import io.github.daioooor36.tripbook.domain.Payment
import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable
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
    /** 여행 썸네일: 앱 내부 저장소(files/covers/)의 파일 이름. DB v2 */
    @ColumnInfo(defaultValue = "NULL") val coverImage: String? = null,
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

@Serializable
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
    /** 여러 사람이 나눠 내는 지출인지. false면 결제한 사람의 개인 지출 */
    val shared: Boolean = false,
    /** 결제한 사람 (Trip.members 인덱스) */
    val paidBy: Int = 0,
    val memo: String = "",
    val sortKey: Long = System.currentTimeMillis(),
    /**
     * 나눠 낼 사람 (Trip.members 인덱스). shared=true일 때만 의미가 있고, 비어 있으면 동행자 전원. DB v2
     */
    @ColumnInfo(defaultValue = "") val participants: List<Int> = emptyList(),
    /** 여러 사람이 나눠 결제했을 때 결제한 사람 전원 (비어 있으면 paidBy 한 명). DB v2 */
    @ColumnInfo(defaultValue = "") val coPayers: List<Int> = emptyList(),
    /** 장소 (트리플 '장소' 열). DB v2 */
    @ColumnInfo(defaultValue = "") val place: String = "",
) {
    /** 결산액 = 금액 - 환급액 */
    val net: Double get() = amount - refund
    /** 원화 환산액. 부동소수 오차 없이 10진수로 계산해 반올림 */
    val krw: Long get() = Exact.krw(amount, rate)
    val refundKrw: Long get() = Exact.krw(refund, rate)
    /** 정산·결산 기준 원화 = 원화 - 환급 원화 */
    val netKrw: Long get() = krw - refundKrw

    /** 이 지출을 부담하는 사람들(정렬, 중복 없음). 개인 지출이면 결제자 한 명 */
    fun splitAmong(memberCount: Int): List<Int> {
        val n = memberCount.coerceAtLeast(1)
        if (!shared) return payersOf(n)
        if (participants.isEmpty()) return (0 until n).toList()
        return participants.filter { it in 0 until n }.distinct().sorted().ifEmpty { payersOf(n) }
    }

    /** 결제한 사람들(정렬, 중복 없음) */
    fun payersOf(memberCount: Int): List<Int> {
        val n = memberCount.coerceAtLeast(1)
        val list = coPayers.filter { it in 0 until n }.distinct().sorted()
        return list.ifEmpty { listOf(paidBy.coerceIn(0, n - 1)) }
    }

    /** 결제한 사람과 부담하는 사람이 같은 한 명인 지출 (정산에 영향 없음) */
    fun isPersonal(memberCount: Int): Boolean {
        val among = splitAmong(memberCount)
        return among.size == 1 && payersOf(memberCount) == among
    }
}
