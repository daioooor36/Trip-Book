package io.github.daioooor36.tripbook.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/** 트리플 가계부와 같은 지출 카테고리 */
enum class Category(val label: String, val emoji: String, val color: Long) {
    FLIGHT("항공", "✈️", 0xFF5B8DEF),
    STAY("숙소", "🏨", 0xFF9B7BEA),
    TRANSPORT("교통", "🚃", 0xFF3BB3C3),
    FOOD("식비", "🍜", 0xFFF59E42),
    SHOPPING("쇼핑", "🛍️", 0xFFEF6A8A),
    TOUR("관광", "🎡", 0xFF56C271),
    ETC("기타", "💬", 0xFF9AA3AD);

    companion object {
        private val aliases = mapOf(
            "항공권" to FLIGHT, "비행기" to FLIGHT,
            "숙박" to STAY, "호텔" to STAY,
            "교통비" to TRANSPORT,
            "음식" to FOOD, "식당" to FOOD, "식사" to FOOD, "카페" to FOOD,
            "쇼핑비" to SHOPPING,
            "관광비" to TOUR, "액티비티" to TOUR, "입장료" to TOUR, "투어" to TOUR,
        )

        fun parse(text: String): Category {
            val t = text.trim()
            return entries.firstOrNull { it.label == t || it.name.equals(t, ignoreCase = true) }
                ?: aliases[t]
                ?: ETC
        }
    }
}

enum class Payment(val label: String) {
    CASH("현금"), CARD("카드"), IC("교통카드"), ETC("기타");

    companion object {
        fun parse(text: String): Payment? {
            val t = text.trim().uppercase(Locale.ROOT)
            return when {
                t.isEmpty() -> null
                t == "현금" || t == "CASH" -> CASH
                t == "카드" || t == "신용카드" || t == "체크카드" || t == "CARD" -> CARD
                t == "교통카드" || t == "IC카드" || t == "IC" -> IC
                t == "기타" || t == "ETC" -> ETC
                else -> null
            }
        }

        /** 항목명 괄호 안의 결제수단 표기(예: "(현금)", "(2인, IC카드)")에서 추정 */
        fun guessFromTitle(title: String): Payment = when {
            title.contains("현금") -> CASH
            title.contains("IC카드", ignoreCase = true) || title.contains("교통카드") -> IC
            else -> CARD
        }
    }
}

data class CurrencyInfo(
    val code: String,
    val name: String,
    val symbol: String,
    val decimals: Int,
    /** 환율 표기 단위. 엔·동·루피아는 100단위로 표기(100엔 = 840원) */
    val quoteUnit: Int,
    /** 오프라인 기본 환율 (1단위당 원화). 실제 값은 여행마다 수정 */
    val defaultKrw: Double,
)

object Currencies {
    val all = listOf(
        CurrencyInfo("KRW", "대한민국 원", "₩", 0, 1, 1.0),
        CurrencyInfo("JPY", "일본 엔", "¥", 0, 100, 9.4),
        CurrencyInfo("USD", "미국 달러", "$", 2, 1, 1400.0),
        CurrencyInfo("EUR", "유로", "€", 2, 1, 1600.0),
        CurrencyInfo("CNY", "중국 위안", "元", 2, 1, 195.0),
        CurrencyInfo("TWD", "대만 달러", "NT$", 0, 1, 44.0),
        CurrencyInfo("HKD", "홍콩 달러", "HK$", 2, 1, 180.0),
        CurrencyInfo("THB", "태국 바트", "฿", 2, 1, 41.0),
        CurrencyInfo("VND", "베트남 동", "₫", 0, 100, 0.055),
        CurrencyInfo("PHP", "필리핀 페소", "₱", 2, 1, 24.0),
        CurrencyInfo("SGD", "싱가포르 달러", "S$", 2, 1, 1080.0),
        CurrencyInfo("MYR", "말레이시아 링깃", "RM", 2, 1, 320.0),
        CurrencyInfo("IDR", "인도네시아 루피아", "Rp", 0, 100, 0.085),
        CurrencyInfo("GBP", "영국 파운드", "£", 2, 1, 1850.0),
        CurrencyInfo("CHF", "스위스 프랑", "CHF", 2, 1, 1700.0),
        CurrencyInfo("AUD", "호주 달러", "A$", 2, 1, 920.0),
        CurrencyInfo("NZD", "뉴질랜드 달러", "NZ$", 2, 1, 820.0),
        CurrencyInfo("CAD", "캐나다 달러", "C$", 2, 1, 1010.0),
    )
    private val byCode = all.associateBy { it.code }

    fun get(code: String): CurrencyInfo =
        byCode[code.uppercase(Locale.ROOT)] ?: CurrencyInfo(code.uppercase(Locale.ROOT), code, code, 2, 1, 1.0)

    fun isKnown(code: String) = byCode.containsKey(code.uppercase(Locale.ROOT))
}

/** 돈 계산은 부동소수점 대신 10진수로: 2420 × 8.4 가 20327.999… 이 되는 일을 막는다 */
object Exact {
    fun decimal(v: Double): java.math.BigDecimal = java.math.BigDecimal(v.toString())

    /** amount × rate 를 원 단위로 반올림 (0.5는 0에서 먼 쪽으로, 음수도 대칭) */
    fun krw(amount: Double, rate: Double): Long =
        decimal(amount).multiply(decimal(rate)).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
}

/**
 * 면세 환급액 계산.
 * - 세금 = 세금 포함 가격이면 금액 × 세율/(100+세율), 아니면 금액 × 세율/100
 * - 수수료 = 금액 × 수수료율/100 (환급 창구가 구매 금액 기준으로 떼는 방식. 예: 일본 1.55%)
 * - 환급액 = 세금 − 수수료 (0 미만이면 0), 통화 소수 자리에서 **버림** (실제 환급은 보통 끝전을 버린다)
 * 모두 BigDecimal로 계산해 부동소수 오차가 없다.
 */
object TaxRefund {
    data class Result(val tax: Double, val fee: Double, val refund: Double)

    /** 통화별로 먼저 보여줄 세율(%) */
    fun presets(currency: String): List<Double> = when (currency) {
        "JPY" -> listOf(10.0, 8.0)
        "KRW" -> listOf(10.0)
        "EUR" -> listOf(20.0, 19.0, 10.0)
        "GBP" -> listOf(20.0)
        "THB" -> listOf(7.0)
        "SGD" -> listOf(9.0)
        "TWD" -> listOf(5.0)
        "CHF" -> listOf(8.1)
        "AUD" -> listOf(10.0)
        "CNY" -> listOf(13.0)
        else -> listOf(10.0)
    }

    fun calculate(amount: Double, taxRate: Double, feeRate: Double, taxIncluded: Boolean, decimals: Int): Result {
        val a = Exact.decimal(amount)
        val r = Exact.decimal(taxRate)
        val hundred = java.math.BigDecimal(100)
        val mc = java.math.MathContext.DECIMAL64
        val tax = if (taxIncluded) a.multiply(r).divide(hundred.add(r), mc) else a.multiply(r).divide(hundred, mc)
        val fee = a.multiply(Exact.decimal(feeRate)).divide(hundred, mc)
        val down = java.math.RoundingMode.DOWN
        val taxR = tax.setScale(decimals, down)
        val feeR = fee.setScale(decimals, java.math.RoundingMode.UP) // 수수료는 올림 → 환급액을 크게 잡지 않음
        val refund = taxR.subtract(feeR).max(java.math.BigDecimal.ZERO).setScale(decimals, down)
        return Result(taxR.toDouble(), feeR.toDouble(), refund.toDouble())
    }
}

object Money {
    private val symbols = DecimalFormatSymbols(Locale.KOREA)

    private fun pattern(decimals: Int): DecimalFormat =
        if (decimals == 0) DecimalFormat("#,##0", symbols)
        else DecimalFormat("#,##0." + "#".repeat(decimals), symbols)

    fun krw(value: Long): String = pattern(0).format(value) + "원"

    fun number(value: Double, decimals: Int = 2): String = pattern(decimals).format(value)

    /** 예: ¥2,420 / $12.5 / 798,600원 */
    fun amount(value: Double, code: String): String {
        val c = Currencies.get(code)
        if (c.code == "KRW") return krw(value.roundToLong())
        val sign = if (value < 0) "-" else ""
        return sign + c.symbol + pattern(c.decimals).format(abs(value))
    }

    /** 환율 표기: "100엔 = 840원" 형태의 단위 기준 값 */
    fun quoteRate(krwPerUnit: Double, code: String): Double = krwPerUnit * Currencies.get(code).quoteUnit

    fun rateLabel(krwPerUnit: Double, code: String): String {
        val c = Currencies.get(code)
        val q = quoteRate(krwPerUnit, code)
        return "${c.quoteUnit} ${c.code} = ${number(q, 2)}원"
    }

    /** "1,234.5" / "₩1,234" / " 2 420 " → 1234.5 */
    fun parse(text: String): Double? {
        val cleaned = text.trim()
            .replace(",", "").replace(" ", "").replace(" ", "")
            .replace("원", "").replace("₩", "").replace("¥", "").replace("$", "")
        if (cleaned.isEmpty() || cleaned == "-") return null
        return cleaned.toDoubleOrNull()
    }
}

/** 일차 라벨: 0 = 여행준비, n = n일차 */
object Days {
    fun label(day: Int): String = if (day <= 0) "여행준비" else "${day}일차"

    private val dayRegex = Regex("""^(?:day\s*)?(\d+)\s*(?:일차|일|day)?$""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Int? {
        val t = text.trim()
        if (t.isEmpty()) return null
        if (t.contains("준비") || t.equals("prep", true)) return 0
        return dayRegex.find(t)?.groupValues?.get(1)?.toIntOrNull()
    }
}
