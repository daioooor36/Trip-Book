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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Payment.entries.forEachIndexed { i, p ->
                            SegmentedButton(
                                selected = draft.payment == p,
                                onClick = { onChange { it.copy(payment = p) } },
                                shape = SegmentedButtonDefaults.itemShape(i, Payment.entries.size),
                                icon = {},
                            ) { Text(p.label, maxLines = 1) }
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
                            val currency = Currencies.get(draft.currency)
                            OutlinedTextField(
                                value = draft.refundText,
                                onValueChange = { v -> onChange { it.copy(refundText = v.filter { c -> c.isDigit() || c == '.' }) } },
                                label = { Text("면세 환급액 (택스리펀)") }, prefix = { Text(currency.symbol + " ") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) keypad = false },
                            )
                            val refund = Money.parse(draft.refundText)
                            val amount = draft.amount
                            val rate = draft.krwPerUnit
                            if (refund != null && refund != 0.0 && amount != null && rate != null) {
                                Text(
                                    "결산액 ${Money.amount(amount - refund, draft.currency)} (${Money.krw(Exact.krw(amount, rate) - Exact.krw(refund, rate))})",
                                    style = MaterialTheme.typography.bodyMedium, color = RefundColor, fontWeight = FontWeight.SemiBold,
                                )
                            }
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

/** 결제한 사람 + 나눠 낼 사람. 동행자가 많아도 한눈에 보이도록 줄바꿈 배치 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeopleSection(
    draft: ExpenseDraft,
    trip: Trip,
    onChange: ((ExpenseDraft) -> ExpenseDraft) -> Unit,
    onAdd: () -> Unit,
) {
    val members = trip.members
    val n = members.size
    var multiPay by rememberSaveable(draft.id) { mutableStateOf(draft.payers.size > 1) }

    if (n <= 1) {
        Labeled("함께한 사람") {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MemberAvatar(members.firstOrNull() ?: "나", 0, selected = true, onClick = {})
                AddMemberAvatar(onAdd)
            }
            Text(
                "동행자를 추가하면 누가 결제했고 누구와 나눴는지 기록해 1/N 정산을 할 수 있어요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    Labeled("결제한 사람", trailing = {
        TextButton(onClick = {
            multiPay = !multiPay
            if (!multiPay && draft.payers.size > 1) onChange { it.copy(payers = setOf(it.payers.min())) }
        }) { Text(if (multiPay) "한 명만" else "여러 명이 나눠 결제") }
    }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            members.forEachIndexed { i, name ->
                MemberAvatar(
                    name = if (i == 0) "$name(나)" else name, index = i, selected = i in draft.payers,
                    onClick = {
                        onChange { d ->
                            if (!multiPay) d.copy(payers = setOf(i))
                            else {
                                val next = if (i in d.payers) d.payers - i else d.payers + i
                                d.copy(payers = next.ifEmpty { setOf(i) })
                            }
                        }
                    },
                )
            }
            AddMemberAvatar(onAdd)
        }
    }

    // 미리보기용 지출로 1원 단위까지 정확한 분담액 계산
    val preview = draft.amount?.let { draft.copy(sortKey = 0).toExpense(trip.id) }
    val shares = preview?.let { Settler.shares(it, n) }
    Labeled("나눠 낼 사람", trailing = {
        Row {
            TextButton(onClick = { onChange { it.copy(participants = (0 until n).toSet()) } }) { Text("전원") }
            TextButton(onClick = { onChange { it.copy(participants = it.payers.toSet()) } }) { Text("결제자만") }
        }
    }) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            members.forEachIndexed { i, name ->
                val selected = i in draft.participants
                MemberAvatar(
                    name = if (i == 0) "$name(나)" else name, index = i, selected = selected,
                    badge = if (selected && shares != null) Money.krw(shares[i]) else null,
                    onClick = {
                        onChange { d ->
                            val next = if (i in d.participants) d.participants - i else d.participants + i
                            d.copy(participants = next.ifEmpty { d.participants })
                        }
                    },
                )
            }
            AddMemberAvatar(onAdd)
        }
        val k = draft.participants.size
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Text(
                when {
                    draft.isPersonal -> "${members.getOrElse(draft.payers.first()) { "?" }}의 개인 지출이에요 (정산에 포함되지 않아요)"
                    preview != null -> "${k}명이 나눠요 · 결산 ${Money.krw(preview.netKrw)}" +
                        if (Math.floorMod(preview.netKrw, k.toLong()) != 0L) {
                            val rest = Math.floorMod(preview.netKrw, k.toLong())
                            " · 나누어떨어지지 않는 ${rest}원은 결제자부터 1원씩 더 부담"
                        } else ""
                    else -> "${k}명이 나눠요"
                },
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Start,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
