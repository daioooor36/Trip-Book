package io.github.daioooor36.tripbook.ui.trip

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.LedgerSummary
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Settler
import io.github.daioooor36.tripbook.domain.Stats
import io.github.daioooor36.tripbook.ui.theme.RefundColor

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LedgerList(
    trip: Trip,
    expenses: List<Expense>,
    myOnly: Boolean,
    onMyOnly: (Boolean) -> Unit,
    category: Category?,
    onCategory: (Category?) -> Unit,
    selectedId: Long?,
    onClick: (Expense) -> Unit,
    onAddForDay: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val canSplit = trip.members.size > 1 || expenses.any { it.shared }
    val filtered = expenses
        .filter { !myOnly || (!it.shared && it.paidBy == 0) }
        .filter { category == null || it.category == category }
    val byDay = filtered.groupBy { it.day }.toSortedMap()

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 112.dp)) {
        item(key = "summary") {
            SummaryCard(trip, expenses, myOnly, Modifier.padding(16.dp))
        }
        item(key = "filters") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (canSplit) {
                    FilterChip(selected = myOnly, onClick = { onMyOnly(!myOnly) }, label = { Text("내 비용만 보기") })
                }
                FilterChip(selected = category == null, onClick = { onCategory(null) }, label = { Text("전체") })
                Category.entries.forEach { c ->
                    FilterChip(
                        selected = category == c,
                        onClick = { onCategory(if (category == c) null else c) },
                        label = { Text("${c.emoji} ${c.label}") },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (expenses.isEmpty()) {
            item(key = "empty") {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("아직 기록한 지출이 없어요", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "항공권·숙소처럼 출발 전에 쓴 돈은 '여행준비'로, 현지 지출은 일차별로 기록하세요. 시트에서 내려받은 CSV는 오른쪽 위 메뉴에서 가져올 수 있어요.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        byDay.forEach { (day, list) ->
            stickyHeader(key = "day-$day") {
                DayHeader(trip, day, list, onAdd = { onAddForDay(day) })
            }
            items(list, key = { it.id }) { e ->
                ExpenseRow(trip, e, selected = e.id == selectedId, onClick = { onClick(e) })
            }
        }
    }
}

@Composable
private fun SummaryCard(trip: Trip, expenses: List<Expense>, myOnly: Boolean, modifier: Modifier) {
    val sum = LedgerSummary.of(expenses)
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(18.dp)) {
            if (myOnly) {
                val me = Settler.settle(trip.members, expenses).members.first()
                Text("내가 쓴 돈 (개인 지출 + 공동경비 1/N)", style = MaterialTheme.typography.labelLarge)
                Text(Money.krw(me.totalSpent), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "개인 ${Money.krw(me.personal)} · 공동경비 부담 ${Money.krw(me.share)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                return@Column
            }
            Text("총 지출 (원화 환산)", style = MaterialTheme.typography.labelLarge)
            Text(Money.krw(sum.totalKrw), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            if (sum.refundKrw != 0L) {
                Text(
                    "면세 환급 −${Money.krw(sum.refundKrw)} → 결산 ${Money.krw(sum.netKrw)}",
                    style = MaterialTheme.typography.bodySmall, color = RefundColor, fontWeight = FontWeight.SemiBold,
                )
            }
            if (sum.byCurrency.size > 1 || sum.byCurrency.firstOrNull()?.first != "KRW") {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    sum.byCurrency.forEach { (code, total) ->
                        Column {
                            Text(code, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f))
                            Text(Money.amount(total, code), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeader(trip: Trip, day: Int, list: List<Expense>, onAdd: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(dayHeader(trip, day), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(Money.krw(list.sumOf { it.krw }), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onAdd) { Text("+ 추가") }
        }
    }
}

@Composable
fun CategoryBadge(category: Category, size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(Color(category.color).copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(category.emoji, style = if (size >= 40) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ExpenseRow(trip: Trip, e: Expense, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        Modifier.fillMaxWidth().background(bg).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(e.category)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val meta = buildList {
                    add(e.category.label)
                    add(e.payment.label)
                    if (trip.members.size > 1) add(trip.members.getOrElse(e.paidBy) { "?" } + " 결제")
                }.joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                if (e.shared) Tag("공동")
                if (e.refund != 0.0) Tag("면세", RefundColor)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                Money.amount(e.amount, e.currency),
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = if (e.amount < 0) RefundColor else MaterialTheme.colorScheme.onSurface,
            )
            if (e.currency != "KRW") {
                Text(Money.krw(e.krw), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (e.refund != 0.0) {
                Text("환급 −${Money.amount(e.refund, e.currency)}", style = MaterialTheme.typography.labelSmall, color = RefundColor)
            }
        }
    }
}

@Composable
fun Tag(text: String, color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** 펼친 화면 오른쪽 패널: 아무 지출도 선택하지 않았을 때 보여주는 요약 */
@Composable
fun SidePanelSummary(trip: Trip, expenses: List<Expense>, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("한눈에 보기", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "왼쪽 목록에서 지출을 누르면 이 자리에서 바로 수정할 수 있어요.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAdd) { Text("+ 지출 추가") }
        val cats = Stats.byCategory(expenses, applyRefund = false)
        if (cats.isNotEmpty()) {
            Text("카테고리", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            cats.forEach { CategoryBar(it.category, it.krw, it.ratio) }
        }
        val s = Settler.settle(trip.members, expenses)
        if (trip.members.size > 1 && s.sharedTotal != 0L) {
            Text("1/N 정산", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (s.transfers.isEmpty()) Text("정산할 금액이 없어요")
            s.transfers.forEach { t ->
                Text("${trip.members[t.from]} → ${trip.members[t.to]}  ${Money.krw(t.amount)}", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
fun CategoryBar(category: Category, krw: Long, ratio: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(category, size = 32)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(category.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${"%.1f".format(ratio * 100)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(Money.krw(krw), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                Box(Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(category.color)))
            }
        }
    }
}
