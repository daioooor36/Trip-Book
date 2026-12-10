package io.github.daioooor36.tripbook.ui.trip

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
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
    val n = trip.members.size
    val filtered = expenses
        .filter { !myOnly || Settler.shareOf(it, n, 0) != 0L }
        .filter { category == null || it.category == category }
    val byDay = filtered.groupBy { it.day }.toSortedMap()

    LazyColumn(modifier, contentPadding = PaddingValues(bottom = 112.dp)) {
        item(key = "summary") {
            SummaryHero(trip, expenses, myOnly, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp))
        }
        item(key = "filters") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (canSplit) PillChip("내 비용만", myOnly, onClick = { onMyOnly(!myOnly) }, leading = "🙋")
                PillChip("전체", category == null, onClick = { onCategory(null) })
                val used = expenses.map { it.category }.toSet()
                Category.entries.filter { it in used || it == category }.forEach { c ->
                    PillChip(c.label, category == c, onClick = { onCategory(if (category == c) null else c) }, leading = c.emoji)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        if (expenses.isEmpty()) {
            item(key = "empty") {
                SectionCard(Modifier.padding(horizontal = 16.dp)) {
                    Text("아직 기록한 지출이 없어요", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "항공권·숙소처럼 출발 전에 쓴 돈은 '여행준비'로, 현지 지출은 일차별로 기록하세요. 트리플 CSV나 시트 CSV는 오른쪽 위 메뉴에서 가져올 수 있어요.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item(key = "nofilter") {
                Text(
                    "조건에 맞는 지출이 없어요",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(32.dp), textAlign = TextAlign.Center,
                )
            }
        }
        byDay.forEach { (day, list) ->
            item(key = "day-$day") {
                DayHeader(trip, day, list, myOnly, onAdd = { onAddForDay(day) })
            }
            itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                ExpenseRow(trip, e, myOnly, selected = e.id == selectedId, last = i == list.lastIndex, onClick = { onClick(e) })
            }
            item(key = "gap-$day") { Spacer(Modifier.height(12.dp)) }
        }
    }
}

private val GroupTop = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
private val GroupBottom = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

@Composable
private fun SummaryHero(trip: Trip, expenses: List<Expense>, myOnly: Boolean, modifier: Modifier) {
    val sum = LedgerSummary.of(expenses)
    CoverHero(trip, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(periodText(trip) ?: "날짜 미정", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(28.dp))
        if (myOnly) {
            val me = Settler.settle(trip.members, expenses).members.first()
            Text("${trip.members.first()}(나)가 쓴 돈", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
            Text(Money.krw(me.totalSpent), style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp))
            Text(
                "개인 ${Money.krw(me.personal)} · 함께 쓴 돈 중 내 몫 ${Money.krw(me.share)}",
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f),
            )
            return@CoverHero
        }
        Text("총 지출", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
        Text(Money.krw(sum.totalKrw), style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp))
        if (sum.refundKrw != 0L) {
            Text(
                "면세 환급 −${Money.krw(sum.refundKrw)} → 결산 ${Money.krw(sum.netKrw)}",
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = Color(0xFFB6F5D8),
            )
        }
        val foreign = sum.byCurrency.size > 1 || sum.byCurrency.firstOrNull()?.first != "KRW"
        if (foreign || trip.members.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (trip.members.size > 1) GlassChip("👥 ${trip.members.size}명", strong = true)
                if (foreign) sum.byCurrency.forEach { (code, total) -> GlassChip("$code ${Money.amount(total, code)}") }
            }
        }
    }
}

@Composable
private fun DayHeader(trip: Trip, day: Int, list: List<Expense>, myOnly: Boolean, onAdd: () -> Unit) {
    val n = trip.members.size
    val total = if (myOnly) list.sumOf { Settler.shareOf(it, n, 0) } else list.sumOf { it.krw }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(GroupTop)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(start = 18.dp, end = 6.dp, top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(dayHeader(trip, day), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("${list.size}건 · ${Money.krw(total)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onAdd) {
            Icon(Icons.Rounded.AddCircleOutline, "이 날 지출 추가", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun CategoryBadge(category: Category, size: Int = 44) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size * 0.34f).dp)).background(Color(category.color).copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(category.emoji, fontSize = (size * 0.46f).sp)
    }
}

@Composable
private fun ExpenseRow(trip: Trip, e: Expense, myOnly: Boolean, selected: Boolean, last: Boolean, onClick: () -> Unit) {
    val n = trip.members.size
    val shape = if (last) GroupBottom else androidx.compose.ui.graphics.RectangleShape
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerLowest)
    ) {
        Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .padding(bottom = if (last) 6.dp else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryBadge(e.category)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val meta = buildList {
                        if (e.place.isNotBlank()) add(e.place) else add(e.payment.label)
                        if (n > 1) add(e.payersOf(n).joinToString(",") { trip.members.getOrElse(it) { "?" } } + " 결제")
                    }.joinToString(" · ")
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (!e.isPersonal(n)) Tag("${e.splitAmong(n).size}명")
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
                if (myOnly && !e.isPersonal(n)) {
                    Text("내 몫 ${Money.krw(Settler.shareOf(e, n, 0))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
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
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

/** 펼친 화면 오른쪽 패널: 아무 지출도 선택하지 않았을 때 보여주는 요약 */
@Composable
fun SidePanelSummary(trip: Trip, expenses: List<Expense>, onAdd: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("한눈에 보기", style = MaterialTheme.typography.headlineSmall)
        Text(
            "왼쪽 목록에서 지출을 누르면 이 자리에서 바로 수정할 수 있어요.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onAdd, shape = RoundedCornerShape(50)) {
            Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("지출 추가")
        }
        val cats = Stats.byCategory(expenses, applyRefund = false)
        if (cats.isNotEmpty()) {
            Text("카테고리", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            cats.forEach { CategoryBar(it.category, it.krw, it.ratio) }
        }
        val s = Settler.settle(trip.members, expenses)
        if (trip.members.size > 1 && s.sharedTotal != 0L) {
            Text("1/N 정산", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (s.transfers.isEmpty()) Text("정산할 금액이 없어요")
            s.transfers.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${trip.members[t.from]} → ${trip.members[t.to]}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(Money.krw(t.amount), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun CategoryBar(category: Category, krw: Long, ratio: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CategoryBadge(category, size = 36)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row {
                Text(category.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text("${"%.1f".format(ratio * 100)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(Money.krw(krw), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                Box(Modifier.fillMaxWidth(ratio.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(category.color)))
            }
        }
    }
}
