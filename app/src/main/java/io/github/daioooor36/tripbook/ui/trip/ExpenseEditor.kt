package io.github.daioooor36.tripbook.ui.trip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Days
import io.github.daioooor36.tripbook.domain.Exact
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Payment
import io.github.daioooor36.tripbook.domain.Settler
import io.github.daioooor36.tripbook.domain.TaxRefund
import io.github.daioooor36.tripbook.ui.ExpenseDraft
import io.github.daioooor36.tripbook.ui.theme.RefundColor

/**
 * 지출 입력·수정 화면.
 * - 금액은 큰 숫자 + 전용 키패드 (시스템 키보드의 소수점/마이너스 문제 없음)
 * - 결제한 사람·나눠 낼 사람은 동그라미로 고르고, 여기서 바로 동행자를 추가
 * - 장소·면세 환급·메모는 '더보기'
 * 접힌 화면에서는 전체 화면, 펼친 화면에서는 오른쪽 패널(embedded)에 들어간다.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ExpenseEditor(
    draft: ExpenseDraft,
    trip: Trip,
    expenses: List<Expense>,
    embedded: Boolean,
    onChange: ((ExpenseDraft) -> ExpenseDraft) -> Unit,
    onSave: (keepOpen: Boolean) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
    onAddMember: (String) -> Unit,
) {
    val isNew = draft.id == 0L
    val focus = LocalFocusManager.current
    var keypad by rememberSaveable(draft.id) { mutableStateOf(isNew && draft.amountText.isEmpty()) }
    var more by rememberSaveable(draft.id) { mutableStateOf(draft.refundText.isNotEmpty() || draft.memo.isNotEmpty() || draft.place.isNotEmpty()) }
    var addingMember by remember { mutableStateOf(false) }
    var editingRate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(if (embedded) Modifier.imePadding() else Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            // ----- 상단 바 -----
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "닫기") }
                Text(if (isNew) "지출 추가" else "지출 수정", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, modifier = Modifier.weight(1f))
                KindToggle(draft.isRefund) { refund -> onChange { it.copy(isRefund = refund) } }
                if (!isNew) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "삭제", tint = MaterialTheme.colorScheme.error) }
            }

            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
                    .let { if (!embedded) it.widthIn(max = 680.dp) else it },
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                AmountHero(
                    draft = draft, trip = trip, active = keypad,
                    onClick = { focus.clearFocus(); keypad = true },
                    onCurrency = { code -> onChange { it.copy(currency = code, rateText = ExpenseDraft.rateText(trip, code)) } },
                    onEditRate = { editingRate = true },
                )

                // 항목명
                TextField(
                    value = draft.title, onValueChange = { v -> onChange { it.copy(title = v) } },
                    placeholder = { Text("어디에 쓰셨나요?  예: 이치란 라멘") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    textStyle = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) keypad = false },
                )

                Labeled("카테고리") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Category.entries.forEach { c ->
                            CategoryButton(c, draft.category == c) { onChange { it.copy(category = c) } }
                        }
                    }
                }

                Labeled("언제") {
                    val maxDay = maxOf(trip.dayCount() ?: 0, expenses.maxOfOrNull { it.day } ?: 0, draft.day, 1) + 1
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items((0..maxDay).toList()) { d ->
                            val date = trip.dateOfDay(d)
                            DayPill(
                                title = Days.label(d),
                                subtitle = date?.let { "${it.monthValue}.${it.dayOfMonth}" } ?: if (d == 0) "출발 전" else null,
                                selected = draft.day == d,
                            ) { onChange { it.copy(day = d) } }
                        }
                    }
                }

                Labeled("결제수단") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Payment.entries.forEach { p ->
                            val selected = draft.payment == p
                            Box(
                                Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.surfaceContainerLowest else Color.Transparent)
                                    .clickable { onChange { it.copy(payment = p) } },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    p.label, maxLines = 1, softWrap = false,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                PeopleSection(draft, trip, onChange, onAdd = { focus.clearFocus(); addingMember = true })

                // 더보기
                Column {
                    TextButton(onClick = { more = !more }, modifier = Modifier.padding(start = 0.dp)) {
                        Text((if (more) "▲ " else "▼ ") + "장소 · 면세 환급 · 메모")
                    }
                    AnimatedVisibility(more) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = draft.place, onValueChange = { v -> onChange { it.copy(place = v) } },
                                label = { Text("장소") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) keypad = false },
                            )
                            if (!draft.isRefund) RefundSection(draft, onChange, onFocus = { keypad = false })
                            OutlinedTextField(
                                value = draft.memo, onValueChange = { v -> onChange { it.copy(memo = v) } },
                                label = { Text("메모") }, minLines = 2,
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) keypad = false },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // ----- 하단: 키패드 또는 저장 버튼 -----
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            if (keypad) {
                AmountKeypad(
                    decimals = Currencies.get(draft.currency).decimals,
                    value = draft.amountText,
                    onValue = { v -> onChange { it.copy(amountText = v) } },
                    onDone = { keypad = false },
                )
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isNew) OutlinedButton(
                        enabled = draft.isValid, onClick = { onSave(true); keypad = true },
                        modifier = Modifier.height(52.dp),
                    ) { Text("저장 후 계속") }
                    Button(
                        enabled = draft.isValid, onClick = { onSave(false) },
                        modifier = Modifier.weight(1f).height(52.dp),
                    ) { Text(if (isNew) "저장" else "수정 완료", style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }

    if (addingMember) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingMember = false },
            title = { Text("동행자 추가") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("이름") })
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { onAddMember(name.trim()); addingMember = false }) { Text("추가") }
            },
            dismissButton = { TextButton(onClick = { addingMember = false }) { Text("취소") } },
        )
    }
    if (editingRate) {
        val c = Currencies.get(draft.currency)
        var text by remember { mutableStateOf(draft.rateText) }
        AlertDialog(
            onDismissRequest = { editingRate = false },
            title = { Text("환율") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        prefix = { Text("${c.quoteUnit} ${c.code} = ") }, suffix = { Text("원") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    Text("카드 명세서의 실제 환율을 넣으면 원화가 더 정확해져요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = {
                TextButton(enabled = (Money.parse(text) ?: 0.0) > 0, onClick = { onChange { it.copy(rateText = text) }; editingRate = false }) { Text("적용") }
            },
            dismissButton = { TextButton(onClick = { editingRate = false }) { Text("취소") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("이 지출을 삭제할까요?") },
            text = { Text("'${draft.title.ifBlank { draft.category.label }}' 기록이 사라지고 정산에서도 빠져요.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("삭제", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun KindToggle(refund: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceContainer).padding(3.dp),
    ) {
        listOf(false to "지출", true to "환불").forEach { (value, label) ->
            val selected = refund == value
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) (if (value) RefundColor else MaterialTheme.colorScheme.onSurface) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .clickable { onChange(value) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

/** 금액 영역: 통화 선택, 큰 금액, 원화 환산, 환율 칩 */
@Composable
private fun AmountHero(
    draft: ExpenseDraft,
    trip: Trip,
    active: Boolean,
    onClick: () -> Unit,
    onCurrency: (String) -> Unit,
    onEditRate: () -> Unit,
) {
    val c = Currencies.get(draft.currency)
    var menu by remember { mutableStateOf(false) }
    val accent = if (draft.isRefund) RefundColor else MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
            .border(if (active) 2.dp else 0.dp, if (active) accent else Color.Transparent, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                Surface(
                    shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { menu = true },
                ) {
                    Text("${c.code} ${c.symbol}  ▾", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    val tripCodes = (trip.currencies + draft.currency).distinct()
                    tripCodes.forEach { code ->
                        DropdownMenuItem(text = { Text("$code · ${Currencies.get(code).name}", fontWeight = FontWeight.Bold) }, onClick = { onCurrency(code); menu = false })
                    }
                    HorizontalDivider()
                    Currencies.all.filter { it.code !in tripCodes }.forEach { cur ->
                        DropdownMenuItem(text = { Text("${cur.code} · ${cur.name}") }, onClick = { onCurrency(cur.code); menu = false })
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (draft.isRefund) Text("반품·환불", style = MaterialTheme.typography.labelLarge, color = RefundColor, fontWeight = FontWeight.Bold)
        }
        val shown = if (draft.amountText.isEmpty()) "0" else groupDigits(draft.amountText)
        Text(
            (if (draft.isRefund) "−" else "") + c.symbol + " " + shown,
            fontSize = 40.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp,
            color = if (draft.amountText.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f) else if (draft.isRefund) RefundColor else MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val amount = draft.amount
        val rate = draft.krwPerUnit
        if (draft.currency != "KRW") {
            Text(
                if (amount != null && rate != null) "≈ " + Money.krw(Exact.krw(amount, rate)) else "≈ 0원",
                style = MaterialTheme.typography.titleMedium, color = accent, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onEditRate),
                ) {
                    Text(
                        "${c.quoteUnit} ${c.code} = ${draft.rateText}원  ✎",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
        }
    }
}

/** "1234567.5" → "1,234,567.5" (입력 중인 소수점 그대로 유지) */
private fun groupDigits(text: String): String {
    val dot = text.indexOf('.')
    val int = if (dot >= 0) text.substring(0, dot) else text
    val frac = if (dot >= 0) text.substring(dot) else ""
    val grouped = int.reversed().chunked(3).joinToString(",").reversed()
    return grouped.ifEmpty { "0" } + frac
}

/** 금액 전용 키패드 */
@Composable
private fun AmountKeypad(decimals: Int, value: String, onValue: (String) -> Unit, onDone: () -> Unit) {
    fun press(key: String) {
        val next = when (key) {
            "⌫" -> value.dropLast(1)
            "AC" -> ""
            "." -> if (decimals == 0 || value.contains('.')) value else (value.ifEmpty { "0" } + ".")
            else -> {
                val candidate = if (value == "0") key.trimStart('0').ifEmpty { "0" } else value + key
                val dot = candidate.indexOf('.')
                val intDigits = if (dot >= 0) dot else candidate.length
                val fracDigits = if (dot >= 0) candidate.length - dot - 1 else 0
                if (intDigits > 12 || fracDigits > decimals) value
                else if (candidate.startsWith("00")) value else candidate
            }
        }
        onValue(next)
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().height(248.dp).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.weight(3f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("00", "0", ".")).forEach { row ->
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { k ->
                            Key(k, enabled = !(k == "." && decimals == 0)) { press(k) }
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Key("⌫", Modifier.weight(1f).fillMaxWidth()) { press("⌫") }
                Key("AC", Modifier.weight(1f).fillMaxWidth()) { press("AC") }
                Surface(
                    shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(2f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onDone),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("완료", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Key(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Key(label, Modifier.weight(1f).fillMaxHeight(), enabled, onClick)
}

@Composable
private fun Key(label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                label, fontSize = 22.sp, fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
            )
        }
    }
}

@Composable
private fun Labeled(title: String, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
    }
}

@Composable
private fun CategoryButton(c: Category, selected: Boolean, onClick: () -> Unit) {
    val color = Color(c.color)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.width(60.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(if (selected) color else color.copy(alpha = 0.14f))
                .border(if (selected) 2.dp else 0.dp, if (selected) color.copy(alpha = 0.6f) else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(c.emoji, fontSize = 22.sp) }
        Text(
            c.label, style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DayPill(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) null else BorderStroke(0.dp, Color.Transparent),
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) Text(
                subtitle, style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 함께한 사람: 한 사람에 한 줄, 오른쪽에 '결제'와 '함께' 체크 두 개 (트리플 방식).
 * - 결제: 결제한 사람. 여러 명 체크하면 결제액을 나눠 낸 것으로 본다
 * - 함께: 이 지출을 나눠 내는 사람. 이름 아래에 1원 단위 부담액
 * 동행자가 많으면(5명 이상) 처음엔 한 줄 요약만 보이고, 누르면 펼친다 (Splitwise의 '결제·분담 요약' 참고).
 */
@Composable
private fun PeopleSection(
    draft: ExpenseDraft,
    trip: Trip,
    onChange: ((ExpenseDraft) -> ExpenseDraft) -> Unit,
    onAdd: () -> Unit,
) {
    val members = trip.members
    val n = members.size
    val many = n >= 5
    var expanded by rememberSaveable(draft.id, n >= 5) { mutableStateOf(!many) }

    // 미리보기용 지출로 1원 단위까지 정확한 분담액·결제액 계산
    val preview = draft.amount?.let { draft.copy(sortKey = 0).toExpense(trip.id) }
    val shares = preview?.let { Settler.shares(it, n) }
    val paid = preview?.let { Settler.payments(it, n) }
    fun nameOf(i: Int) = members.getOrElse(i) { "?" }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "함께한 사람", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
            )
            if (n > 1 && expanded) {
                ColumnLabel("결제")
                ColumnLabel("함께", onClick = {
                    // '함께' 머리글: 전원 ↔ 결제자만
                    onChange { d ->
                        if (d.participants.size == n) d.copy(participants = d.payers.toSet())
                        else d.copy(participants = (0 until n).toSet())
                    }
                })
            }
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            if (n > 1) {
                // 요약 줄 (많을 때는 이 줄만 보이고, 누르면 펼침)
                PeopleSummary(
                    draft = draft, n = n, nameOf = ::nameOf,
                    perHead = shares?.let { s -> draft.participants.minOfOrNull { s[it] } to draft.participants.maxOfOrNull { s[it] } },
                    expanded = expanded, collapsible = many,
                    onToggle = { expanded = !expanded },
                )
            }
            AnimatedVisibility(expanded || n <= 1) {
                Column {
                    members.forEachIndexed { i, name ->
                        if (n > 1 || i == 0) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLowest, thickness = 1.dp)
                        PersonRow(
                            index = i,
                            name = name,
                            isMe = i == 0,
                            payer = i in draft.payers,
                            together = i in draft.participants,
                            detail = buildList {
                                if (paid != null && draft.payers.size > 1 && i in draft.payers) add("결제 ${Money.krw(paid[i])}")
                                if (shares != null && i in draft.participants && n > 1) add("부담 ${Money.krw(shares[i])}")
                            }.joinToString(" · ").ifEmpty { null },
                            showChecks = n > 1,
                            onPayer = {
                                onChange { d ->
                                    val next = if (i in d.payers) d.payers - i else d.payers + i
                                    d.copy(payers = next.ifEmpty { d.payers })
                                }
                            },
                            onTogether = {
                                onChange { d ->
                                    val next = if (i in d.participants) d.participants - i else d.participants + i
                                    d.copy(participants = next.ifEmpty { d.participants })
                                }
                            },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerLowest, thickness = 1.dp)
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerLowest),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.PersonAdd, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
                        Spacer(Modifier.width(12.dp))
                        Text("동행자 추가", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (n <= 1) {
            Text(
                "동행자를 추가하면 누가 결제했고 누구와 함께 썼는지 기록해 1/N 정산을 할 수 있어요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        val k = draft.participants.size
        val rest = preview?.let { Math.floorMod(it.netKrw, k.toLong()) } ?: 0L
        Text(
            when {
                draft.isPersonal -> "${nameOf(draft.payers.first())}의 개인 지출이에요 · 정산에 들어가지 않아요"
                rest != 0L -> "나누어떨어지지 않는 ${rest}원은 결제자부터 1원씩 더 부담해요"
                else -> "'함께'를 누르면 전원 ↔ 결제자만으로 바꿀 수 있어요"
            },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ColumnLabel(text: String, onClick: (() -> Unit)? = null) {
    Box(
        Modifier.width(52.dp).clip(RoundedCornerShape(8.dp))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = MaterialTheme.typography.labelLarge,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "이건 결제 · 10명 함께 · 1인 54,499~54,500원" + 겹친 아바타 */
@Composable
private fun PeopleSummary(
    draft: ExpenseDraft,
    n: Int,
    nameOf: (Int) -> String,
    perHead: Pair<Long?, Long?>?,
    expanded: Boolean,
    collapsible: Boolean,
    onToggle: () -> Unit,
) {
    val payers = draft.payers.sorted()
    val together = draft.participants.sorted()
    Row(
        Modifier.fillMaxWidth()
            .let { if (collapsible) it.clickable(onClick = onToggle) else it }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 함께하는 사람 겹친 아바타 (최대 4 + 나머지 수)
        Box(Modifier.width((32 + 22 * ((together.size.coerceAtMost(4) - 1).coerceAtLeast(0) + if (together.size > 4) 1 else 0)).dp).height(32.dp)) {
            together.take(4).forEachIndexed { pos, m ->
                Box(
                    Modifier.offset(x = (pos * 22).dp).size(32.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer).padding(2.dp)
                        .clip(CircleShape).background(memberColor(m)),
                    contentAlignment = Alignment.Center,
                ) { Text(nameOf(m).take(1), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
            }
            if (together.size > 4) {
                Box(
                    Modifier.offset(x = (4 * 22).dp).size(32.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer).padding(2.dp)
                        .clip(CircleShape).background(MaterialTheme.colorScheme.inverseSurface),
                    contentAlignment = Alignment.Center,
                ) { Text("+${together.size - 4}", color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val payerText = if (payers.size <= 2) payers.joinToString(", ") { nameOf(it) } else "${nameOf(payers.first())} 외 ${payers.size - 1}명"
            Text(
                "$payerText 결제 · ${if (together.size == n) "전원 ${n}명" else "${together.size}명"} 함께",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val (lo, hi) = perHead ?: (null to null)
            if (lo != null && hi != null && together.size > 1) {
                Text(
                    "1인 " + if (lo == hi) Money.krw(lo) else "${Money.krw(lo)}~${Money.krw(hi)}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        if (collapsible) {
            Icon(
                if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                if (expanded) "접기" else "펼치기", tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PersonRow(
    index: Int,
    name: String,
    isMe: Boolean,
    payer: Boolean,
    together: Boolean,
    detail: String?,
    showChecks: Boolean,
    onPayer: () -> Unit,
    onTogether: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(memberColor(index)), contentAlignment = Alignment.Center) {
            Text(name.take(1).ifEmpty { "?" }, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isMe) {
                    Text("나 ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
                Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (detail != null) Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        if (showChecks) {
            CheckDot(payer, "$name 결제", onPayer)
            CheckDot(together, "$name 함께", onTogether)
        }
    }
}

@Composable
private fun CheckDot(checked: Boolean, description: String, onClick: () -> Unit) {
    Box(
        Modifier.width(52.dp).height(48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(28.dp).clip(CircleShape)
                .background(if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLowest)
                .border(if (checked) 0.dp else 1.5.dp, if (checked) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Check, contentDescription = description + if (checked) " 선택됨" else "",
                tint = if (checked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

/**
 * 면세 환급(택스리펀): 환급액을 직접 넣거나, 세율·수수료율로 계산해서 넣는다.
 * 세율·수수료율·세금 포함 여부는 기기에 기억해 다음 지출에도 그대로 쓴다 (통화별 세율).
 * 저장되는 값은 환급액 하나뿐이라 CSV·정산 규칙은 그대로다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RefundSection(
    draft: ExpenseDraft,
    onChange: ((ExpenseDraft) -> ExpenseDraft) -> Unit,
    onFocus: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("tripbook", android.content.Context.MODE_PRIVATE) }
    val currency = Currencies.get(draft.currency)
    val presets = TaxRefund.presets(currency.code)
    var calc by rememberSaveable(draft.id) { mutableStateOf(false) }
    var taxText by rememberSaveable(draft.id, currency.code) {
        mutableStateOf(prefs.getString("refund.tax.${currency.code}", null) ?: plainPercent(presets.first()))
    }
    var feeText by rememberSaveable(draft.id) { mutableStateOf(prefs.getString("refund.fee", null) ?: "0") }
    var included by rememberSaveable(draft.id) { mutableStateOf(prefs.getBoolean("refund.included", true)) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("면세 환급 (택스리펀)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = { calc = !calc }) { Text(if (calc) "계산 닫기" else "세율로 계산") }
        }
        OutlinedTextField(
            value = draft.refundText,
            onValueChange = { v -> onChange { it.copy(refundText = v.filter { c -> c.isDigit() || c == '.' }) } },
            label = { Text("환급받은 금액") }, prefix = { Text(currency.symbol + " ") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            ),
            modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
        )

        AnimatedVisibility(calc) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("세율", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { p ->
                        PillChip("${plainPercent(p)}%", Money.parse(taxText) == p, onClick = { taxText = plainPercent(p) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PercentField("세율", taxText, { taxText = it }, onFocus, Modifier.weight(1f))
                    PercentField("환급 수수료율", feeText, { feeText = it }, onFocus, Modifier.weight(1f))
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { included = !included }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("가격에 세금 포함", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (included) "일본·유럽처럼 표시 가격 안에 세금이 들어 있음" else "미국처럼 세금이 따로 붙음",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(checked = included, onCheckedChange = { included = it })
                }
                val amount = draft.amount
                val taxRate = Money.parse(taxText)
                val feeRate = Money.parse(feeText) ?: 0.0
                if (amount != null && amount > 0 && taxRate != null && taxRate >= 0 && feeRate >= 0) {
                    val r = TaxRefund.calculate(amount, taxRate, feeRate, included, currency.decimals)
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            RefundLine("세금 (${plainPercent(taxRate)}%${if (included) ", 포함가 기준" else ""})", Money.amount(r.tax, currency.code))
                            if (feeRate > 0) RefundLine("수수료 (구매 금액의 ${plainPercent(feeRate)}%)", "−" + Money.amount(r.fee, currency.code))
                            RefundLine("예상 환급액", Money.amount(r.refund, currency.code), strong = true)
                        }
                    }
                    Button(
                        onClick = {
                            onChange { it.copy(refundText = plainAmount(r.refund, currency.decimals)) }
                            prefs.edit()
                                .putString("refund.tax.${currency.code}", taxText)
                                .putString("refund.fee", feeText)
                                .putBoolean("refund.included", included)
                                .apply()
                            calc = false
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("환급액에 넣기") }
                    Text(
                        "세금은 끝전을 버리고 수수료는 올려서 계산해요. 실제 환급 영수증 금액이 다르면 위 칸을 직접 고쳐 주세요.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text("위에서 금액을 먼저 입력하세요.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        val refund = Money.parse(draft.refundText)
        val amount = draft.amount
        val rate = draft.krwPerUnit
        if (refund != null && refund != 0.0 && amount != null && rate != null) {
            Text(
                "결산액 ${Money.amount(amount - refund, draft.currency)} (${Money.krw(Exact.krw(amount, rate) - Exact.krw(refund, rate))}) · 통계·정산에 반영돼요",
                style = MaterialTheme.typography.bodyMedium, color = RefundColor, fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun PercentField(label: String, value: String, onValue: (String) -> Unit, onFocus: () -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onValue(v.filter { c -> c.isDigit() || c == '.' }.take(6)) },
        label = { Text(label) }, suffix = { Text("%") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        modifier = modifier.onFocusChanged { if (it.isFocused) onFocus() },
    )
}

@Composable
private fun RefundLine(label: String, value: String, strong: Boolean = false) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (strong) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium, color = if (strong) RefundColor else MaterialTheme.colorScheme.onSurface)
    }
}

private fun plainPercent(v: Double): String =
    java.math.BigDecimal(v.toString()).stripTrailingZeros().toPlainString()

private fun plainAmount(v: Double, decimals: Int): String =
    java.math.BigDecimal(v.toString()).setScale(decimals, java.math.RoundingMode.DOWN).stripTrailingZeros().toPlainString()
