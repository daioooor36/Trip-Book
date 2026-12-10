package io.github.daioooor36.tripbook.ui.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.data.Expense
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Days
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.domain.Payment
import io.github.daioooor36.tripbook.ui.ExpenseDraft
import io.github.daioooor36.tripbook.ui.theme.RefundColor
import kotlin.math.roundToLong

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
) {
    val isNew = draft.id == 0L
    val currency = Currencies.get(draft.currency)
    val currencyOptions = (trip.currencies + draft.currency).distinct()
    val maxDay = maxOf(trip.dayCount() ?: 0, expenses.maxOfOrNull { it.day } ?: 0, draft.day, 1) + 1

    Surface(
        color = if (embedded) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(if (embedded) Modifier.imePadding() else Modifier.statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "닫기") }
                Text(if (isNew) "지출 추가" else "지출 수정", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Button(enabled = draft.isValid, onClick = { onSave(false) }) { Text("저장") }
            }

            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)
                    .let { if (!embedded) it.widthIn(max = 640.dp) else it },
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !draft.isRefund, onClick = { onChange { it.copy(isRefund = false) } },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text("지출") }
                    SegmentedButton(
                        selected = draft.isRefund, onClick = { onChange { it.copy(isRefund = true) } },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text("반품·환불") }
                }

                // 금액 + 통화
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.amountText,
                        onValueChange = { v -> onChange { it.copy(amountText = v.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
                        label = { Text("금액") },
                        prefix = { Text(currency.symbol + " ") },
                        textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(currencyOptions) { code ->
                            FilterChip(
                                selected = draft.currency == code,
                                onClick = { onChange { it.copy(currency = code, rateText = ExpenseDraft.rateText(trip, code)) } },
                                label = { Text(code) },
                            )
                        }
                    }
                    val amount = draft.amount
                    val rate = draft.krwPerUnit
                    if (draft.currency != "KRW") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${currency.quoteUnit} ${currency.code} =", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(92.dp))
                            OutlinedTextField(
                                value = draft.rateText,
                                onValueChange = { v -> onChange { it.copy(rateText = v) } },
                                singleLine = true, suffix = { Text("원") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (amount != null && rate != null) {
                        Text(
                            "≈ " + Money.krw((amount * rate).roundToLong()),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (draft.isRefund) RefundColor else MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.title, onValueChange = { v -> onChange { it.copy(title = v) } },
                    label = { Text("항목명") }, placeholder = { Text("예: 테시카가 라멘") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )

                Section("카테고리") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Category.entries.forEach { c ->
                            FilterChip(
                                selected = draft.category == c,
                                onClick = { onChange { it.copy(category = c) } },
                                label = { Text("${c.emoji} ${c.label}") },
                            )
                        }
                    }
                }

                Section("일차") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items((0..maxDay).toList()) { d ->
                            FilterChip(
                                selected = draft.day == d,
                                onClick = { onChange { it.copy(day = d) } },
                                label = {
                                    val date = trip.dateOfDay(d)
                                    Text(if (date != null) "${Days.label(d)} ${date.monthValue}.${date.dayOfMonth}" else Days.label(d))
                                },
                            )
                        }
                    }
                }

                Section("결제수단") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Payment.entries.forEach { p ->
                            FilterChip(selected = draft.payment == p, onClick = { onChange { it.copy(payment = p) } }, label = { Text(p.label) })
                        }
                    }
                }

                if (trip.members.size > 1) Section("함께 쓴 돈") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("공동경비 (1/N 정산)", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (draft.shared) "${trip.members.size}명이 똑같이 나눠요" else "결제한 사람의 개인 지출로 기록돼요",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = draft.shared, onCheckedChange = { v -> onChange { it.copy(shared = v) } })
                    }
                    Text("결제한 사람", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        trip.members.forEachIndexed { i, m ->
                            FilterChip(selected = draft.paidBy == i, onClick = { onChange { it.copy(paidBy = i) } }, label = { Text(m) })
                        }
                    }
                }

                Section("면세 환급 (택스리펀)") {
                    OutlinedTextField(
                        value = draft.refundText,
                        onValueChange = { v -> onChange { it.copy(refundText = v.filter { c -> c.isDigit() || c == '.' || c == ',' }) } },
                        label = { Text("환급액") }, prefix = { Text(currency.symbol + " ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val refund = Money.parse(draft.refundText)
                    val amount = draft.amount
                    val rate = draft.krwPerUnit
                    if (refund != null && refund != 0.0 && amount != null && rate != null) {
                        Text(
                            "결산액 ${Money.amount(amount - refund, draft.currency)} (${Money.krw(((amount - refund) * rate).roundToLong())})",
                            style = MaterialTheme.typography.bodyMedium, color = RefundColor, fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.memo, onValueChange = { v -> onChange { it.copy(memo = v) } },
                    label = { Text("메모") }, minLines = 2, modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isNew) {
                        OutlinedButton(enabled = draft.isValid, onClick = { onSave(true) }) { Text("저장하고 계속 입력") }
                    } else {
                        TextButton(onClick = onDelete) { Text("이 지출 삭제", color = MaterialTheme.colorScheme.error) }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
