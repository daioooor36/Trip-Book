package io.github.daioooor36.tripbook.ui.trip

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Days
import io.github.daioooor36.tripbook.domain.LedgerSummary
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Settler
import io.github.daioooor36.tripbook.domain.Stats
import io.github.daioooor36.tripbook.ui.TripViewModel
import io.github.daioooor36.tripbook.ui.theme.RefundColor
import kotlin.math.roundToLong

/** 펼친 화면에서는 두 열, 접힌 화면에서는 한 열 */
@Composable
private fun AdaptiveColumns(wide: Boolean, left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxSize().padding(horizontal = 4.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = left)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = right)
        }
    } else {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            left(); right()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PaneCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    SectionCard {
        title?.let { SectionTitle(it) }
        content()
    }
}

/** 화면 맨 위의 진한 그라데이션 요약 카드 */
@Composable
private fun GradientHero(content: @Composable ColumnScope.() -> Unit) {
    val p = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(p, Color(0xFF0B7A8F))))
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) { content() }
    }
}

// ---------------- 통계 ----------------

@Composable
fun StatsPane(trip: Trip, expenses: List<Expense>, wide: Boolean) {
    var applyRefund by rememberSaveable { mutableStateOf(false) }
    val cats = Stats.byCategory(expenses, applyRefund)
    val total = cats.sumOf { it.krw }
    val summary = LedgerSummary.of(expenses)

    if (expenses.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("지출을 기록하면 통계가 보여요") }
        return
    }

    AdaptiveColumns(
        wide,
        left = {
            PaneCard("카테고리별 지출") {
                if (summary.refundKrw != 0L) {
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        PillChip("결제 금액", !applyRefund, onClick = { applyRefund = false })
                        PillChip("환급 반영", applyRefund, onClick = { applyRefund = true })
                    }
                }
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    val track = MaterialTheme.colorScheme.surfaceContainer
                    Canvas(Modifier.size(200.dp)) {
                        val stroke = 26.dp.toPx()
                        val d = size.minDimension - stroke
                        val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
                        drawArc(track, 0f, 360f, false, topLeft, Size(d, d), style = Stroke(stroke))
                        var start = -90f
                        cats.filter { it.krw > 0 }.forEach { c ->
                            val sweep = 360f * c.krw / total.coerceAtLeast(1)
                            drawArc(Color(c.category.color), start, (sweep - 1.5f).coerceAtLeast(0.5f), false, topLeft, Size(d, d), style = Stroke(stroke, cap = StrokeCap.Butt))
                            start += sweep
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (applyRefund) "결산 합계" else "총 지출", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Money.krw(total), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                    }
                }
                cats.forEach { CategoryBar(it.category, it.krw, it.ratio) }
            }
        },
        right = {
            PaneCard("일차별 지출") {
                val days = Stats.byDay(expenses, applyRefund)
                val max = days.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                days.forEach { (day, krw) ->
                    Column {
                        Row {
                            Text(dayHeader(trip, day), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(Money.krw(krw), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Bar(krw.toFloat() / max, MaterialTheme.colorScheme.primary)
                    }
                }
            }
            PaneCard("통화별 금액") {
                summary.byCurrency.forEach { (code, amt) ->
                    Row {
                        Text(code, modifier = Modifier.weight(1f))
                        Text(Money.amount(amt, code), fontWeight = FontWeight.SemiBold)
                    }
                }
                summary.refundByCurrency.forEach { (code, amt) ->
                    Row {
                        Text("$code 면세 환급", modifier = Modifier.weight(1f), color = RefundColor)
                        Text("−" + Money.amount(amt, code), color = RefundColor, fontWeight = FontWeight.SemiBold)
                    }
                }
                ThinDivider()
                Row {
                    Text("총금액 (원화)", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    Text(Money.krw(summary.totalKrw), fontWeight = FontWeight.Bold)
                }
                if (summary.refundKrw != 0L) Row {
                    Text("환급 반영 결산", modifier = Modifier.weight(1f), color = RefundColor)
                    Text(Money.krw(summary.netKrw), color = RefundColor, fontWeight = FontWeight.Bold)
                }
            }
            PaneCard("결제수단별") {
                val pays = Stats.byPayment(expenses)
                val sum = pays.sumOf { it.second }.coerceAtLeast(1)
                pays.forEach { (p, krw) ->
                    Column {
                        Row {
                            Text(p.label, modifier = Modifier.weight(1f))
                            Text("${Money.krw(krw)} (${"%.0f".format(krw * 100.0 / sum)}%)", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Bar(krw.toFloat() / sum, MaterialTheme.colorScheme.tertiary)
                    }
                }
            }
        },
    )
}

@Composable
private fun Bar(ratio: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
        Box(Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(color))
    }
}

// ---------------- 1/N 정산 ----------------

@Composable
fun SettlementPane(
    trip: Trip,
    expenses: List<Expense>,
    wide: Boolean,
    onEditMembers: () -> Unit,
    onShare: (String) -> Unit,
) {
    if (trip.members.size < 2) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("🤝", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(12.dp))
            Text("동행자를 추가하면 1/N 정산을 할 수 있어요", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "지출을 기록할 때 결제한 사람과 나눠 낼 사람을 고르면, 누가 누구에게 얼마를 보내야 하는지 1원 단위까지 계산해 드려요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp),
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onEditMembers) { Text("동행자 추가") }
        }
        return
    }
    val s = Settler.settle(trip.members, expenses)
    val verified = s.verified

    AdaptiveColumns(
        wide,
        left = {
            GradientHero {
                Text("함께 쓴 돈 ${s.sharedCount}건 · ${trip.members.size}명", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                Text(Money.krw(s.sharedTotal), style = MaterialTheme.typography.displaySmall.copy(fontSize = 32.sp))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip("송금 ${s.transfers.size}번이면 끝", strong = true)
                    if (verified) GlassChip("✓ 검산 완료")
                }
            }
            PaneCard("보낼 돈") {
                if (s.transfers.isEmpty()) {
                    Text("정산할 금액이 없어요 🎉", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                s.transfers.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MemberDot(t.from, trip.members[t.from])
                        Text("  →  ", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        MemberDot(t.to, trip.members[t.to])
                        Spacer(Modifier.weight(1f))
                        Text(Money.krw(t.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
                // 검산 결과
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (verified) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        if (verified) "✓ 검산 완료 · 보낼 돈 합계 ${Money.krw(s.transfers.sumOf { it.amount })} = 받을 돈 합계, 부담액 합계 = 함께 쓴 돈"
                        else "⚠ 검산 불일치 · 이 화면을 캡처해 개발자에게 알려 주세요",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Button(
                    enabled = verified,
                    onClick = { onShare(Settler.shareText(trip.name, s)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("정산 결과 보내기 (카카오톡 등)") }
                Text(
                    "지출마다 결산 원화(환급 반영)를 나눠 낼 사람 수로 나누고, 나누어떨어지지 않는 몇 원은 결제자부터 1원씩 더 부담해요. 외화는 기록한 환율로 원화로 바꿔 계산해요.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        right = {
            PaneCard("사람별 내역") {
                s.members.forEach { m ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            MemberDot(m.index, if (m.index == 0) "${m.name}(나)" else m.name)
                            Spacer(Modifier.weight(1f))
                            val b = m.balance
                            Text(
                                when {
                                    b > 0 -> "받을 돈 ${Money.krw(b)}"
                                    b < 0 -> "보낼 돈 ${Money.krw(-b)}"
                                    else -> "정산 완료"
                                },
                                color = if (b >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        KeyValue("함께 쓴 돈 중 결제", Money.krw(m.paidShared))
                        KeyValue("함께 쓴 돈 중 부담", Money.krw(m.share))
                        KeyValue("개인 지출", Money.krw(m.personal))
                        KeyValue("총 사용액", Money.krw(m.totalSpent), bold = true)
                    }
                    if (m.index != s.members.lastIndex) ThinDivider()
                }
            }
            OutlinedButton(onClick = onEditMembers) { Text("동행자 편집") }
        },
    )
}

@Composable
private fun MemberDot(index: Int, name: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(androidx.compose.foundation.shape.CircleShape).background(memberColor(index)), contentAlignment = Alignment.Center) {
            Text(name.take(1), style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(6.dp))
        Text(name, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun KeyValue(key: String, value: String, bold: Boolean = false) {
    Row {
        Text(key, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
}

// ---------------- 환율 계산기 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalculatorPane(trip: Trip, vm: TripViewModel, wide: Boolean) {
    var code by rememberSaveable { mutableStateOf(trip.mainCurrency.takeIf { it != "KRW" } ?: "USD") }
    var input by rememberSaveable { mutableStateOf("") }
    var toKrw by rememberSaveable { mutableStateOf(true) }
    var rateOverride by rememberSaveable(code) { mutableStateOf<String?>(null) }
    var latest by remember { mutableStateOf<Map<String, Double>?>(null) }
    var moreMenu by remember { mutableStateOf(false) }

    val c = Currencies.get(code)
    val tripRateQuote = Money.quoteRate(trip.rateOf(code), code)
    val rateText = rateOverride ?: Money.number(tripRateQuote, 4)
    val krwPerUnit = (Money.parse(rateText) ?: tripRateQuote) / c.quoteUnit
    val value = Money.parse(input)

    AdaptiveColumns(
        wide,
        left = {
            PaneCard("환율 계산기") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (trip.currencies.filter { it != "KRW" } + code).distinct().forEach { k ->
                        FilterChip(selected = code == k, onClick = { code = k }, label = { Text(k) })
                    }
                    Box {
                        TextButton(onClick = { moreMenu = true }) { Text("다른 통화") }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            Currencies.all.filter { it.code != "KRW" }.forEach { cur ->
                                DropdownMenuItem(text = { Text("${cur.code} · ${cur.name}") }, onClick = { code = cur.code; moreMenu = false })
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { v -> input = v.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text(if (toKrw) "${c.name} 금액" else "원화 금액") },
                    prefix = { Text(if (toKrw) c.symbol + " " else "₩ ") },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            value == null -> "금액을 입력하세요"
                            toKrw -> "= " + Money.krw((value * krwPerUnit).roundToLong())
                            else -> "= " + Money.amount(value / krwPerUnit, code)
                        },
                        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { toKrw = !toKrw; input = "" }) { Text("⇄ 바꾸기") }
                }
            }
            PaneCard("빠른 환산표") {
                val steps = when {
                    c.quoteUnit >= 100 && krwPerUnit < 1 -> listOf(10_000.0, 50_000.0, 100_000.0, 500_000.0, 1_000_000.0)
                    c.quoteUnit >= 100 -> listOf(100.0, 500.0, 1_000.0, 5_000.0, 10_000.0)
                    krwPerUnit < 100 -> listOf(10.0, 50.0, 100.0, 500.0, 1_000.0)
                    else -> listOf(1.0, 5.0, 10.0, 50.0, 100.0)
                }
                steps.forEach { a ->
                    Row {
                        Text(Money.amount(a, code), modifier = Modifier.weight(1f))
                        Text(Money.krw((a * krwPerUnit).roundToLong()), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        right = {
            PaneCard("적용 환율") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${c.quoteUnit} ${c.code} =", modifier = Modifier.width(96.dp))
                    OutlinedTextField(
                        value = rateText, onValueChange = { rateOverride = it }, singleLine = true,
                        suffix = { Text("원") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    "여행 환율: ${Money.rateLabel(trip.rateOf(code), code)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = rateOverride != null && Money.parse(rateText) != null,
                        onClick = {
                            vm.updateTrip(
                                trip.copy(
                                    rates = trip.rates + (code to krwPerUnit),
                                    currencies = if (code in trip.currencies) trip.currencies else listOf(code) + trip.currencies,
                                )
                            )
                            rateOverride = null
                        },
                    ) { Text("여행 환율로 저장") }
                }
            }
            PaneCard("최신 환율") {
                Text(
                    "인터넷에서 오늘의 기준 환율을 받아와요(open.er-api.com). 카드사·환전소 환율과는 조금 다를 수 있어요.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { vm.fetchRates { latest = it } }) { Text("최신 환율 불러오기") }
                latest?.let { rates ->
                    val foreign = trip.currencies.filter { it != "KRW" }.ifEmpty { listOf(code) }
                    foreign.forEach { k ->
                        rates[k]?.let { r -> Text(Money.rateLabel(r, k), fontWeight = FontWeight.SemiBold) }
                    }
                    TextButton(onClick = { vm.applyLatestRates(rates); rateOverride = null }) { Text("이 여행의 기본 환율로 적용") }
                }
            }
        },
    )
}

@Suppress("unused")
private fun dayName(day: Int) = Days.label(day)
