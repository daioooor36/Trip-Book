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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Currencies
import io.github.daioooor36.tripbook.domain.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DAY_MS = 86_400_000L

fun periodText(trip: Trip): String? {
    val s = trip.start() ?: return null
    val e = trip.end() ?: s
    val f = DateTimeFormatter.ofPattern("yyyy.MM.dd")
    val f2 = if (s.year == e.year) DateTimeFormatter.ofPattern("MM.dd") else f
    val n = trip.dayCount() ?: 1
    val nights = if (n > 1) "${n - 1}박 ${n}일" else "당일"
    return "${s.format(f)} – ${e.format(f2)} · $nights"
}

fun dayHeader(trip: Trip, day: Int): String {
    val date = trip.dateOfDay(day) ?: return io.github.daioooor36.tripbook.domain.Days.label(day)
    return "${day}일차 · " + date.format(DateTimeFormatter.ofPattern("M.d (E)", Locale.KOREAN))
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TripEditDialog(initial: Trip?, wide: Boolean, onDismiss: () -> Unit, onSave: (Trip) -> Unit) {
    val base = initial ?: Trip(name = "", currencies = listOf("JPY", "KRW"))
    var name by remember { mutableStateOf(base.name) }
    var start by remember { mutableStateOf(base.startDate) }
    var end by remember { mutableStateOf(base.endDate) }
    val currencies = remember { mutableStateListOf<String>().apply { addAll(base.currencies.ifEmpty { listOf("KRW") }) } }
    val rateTexts = remember {
        mutableStateMapOf<String, String>().apply {
            Currencies.all.forEach { c -> put(c.code, Money.number(Money.quoteRate(base.rateOf(c.code), c.code), 4)) }
        }
    }
    val members = remember { mutableStateListOf<String>().apply { addAll(base.members.ifEmpty { listOf("나") }) } }
    var newMember by remember { mutableStateOf("") }
    var pickDates by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = if (wide) MaterialTheme.shapes.extraLarge else MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.surface,
            modifier = if (wide) Modifier.widthIn(max = 640.dp).fillMaxWidth(0.9f).heightIn(max = 760.dp) else Modifier.fillMaxSize(),
        ) {
            Column(Modifier.imePadding()) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "닫기") }
                    Text(if (initial == null) "새 여행" else "여행 정보", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            val rates = currencies.filter { it != "KRW" }.mapNotNull { code ->
                                Money.parse(rateTexts[code].orEmpty())?.takeIf { it > 0 }?.let { code to it / Currencies.get(code).quoteUnit }
                            }.toMap()
                            onSave(
                                base.copy(
                                    name = name.trim(),
                                    startDate = start,
                                    endDate = end ?: start,
                                    currencies = if ("KRW" in currencies) currencies.toList() else currencies + "KRW",
                                    rates = base.rates + rates,
                                    members = members.map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf("나") },
                                )
                            )
                        },
                    ) { Text("저장") }
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it },
                        label = { Text("여행 이름") }, placeholder = { Text("예: 삿포로 3박 4일") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )

                    Section("여행 기간") {
                        OutlinedButton(onClick = { pickDates = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(periodText(base.copy(startDate = start, endDate = end ?: start)) ?: "날짜 선택 (선택 사항)")
                        }
                        Text(
                            "기간을 정하면 일차마다 날짜가 표시돼요. 출발 전 지출은 '여행준비'로 기록하세요.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Section("사용 통화") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Currencies.all.forEach { c ->
                                val selected = c.code in currencies
                                FilterChip(
                                    selected = selected,
                                    enabled = c.code != "KRW",
                                    onClick = { if (selected) currencies.remove(c.code) else currencies.add(0, c.code) },
                                    label = { Text("${c.code} ${c.symbol}") },
                                )
                            }
                        }
                    }

                    val foreign = currencies.filter { it != "KRW" }
                    if (foreign.isNotEmpty()) Section("환율 (지출 입력 시 기본값)") {
                        foreign.forEach { code ->
                            val c = Currencies.get(code)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${c.quoteUnit} ${c.code} =", modifier = Modifier.width(96.dp))
                                OutlinedTextField(
                                    value = rateTexts[code].orEmpty(),
                                    onValueChange = { rateTexts[code] = it },
                                    singleLine = true, suffix = { Text("원") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    Section("동행자 (1/N 정산)") {
                        members.forEachIndexed { i, m ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(
                                    value = m, onValueChange = { members[i] = it }, singleLine = true,
                                    label = { Text(if (i == 0) "나" else "동행자 $i") },
                                    modifier = Modifier.weight(1f),
                                )
                                if (i > 0 && i == members.lastIndex) {
                                    IconButton(onClick = { members.removeAt(i) }) { Icon(Icons.Filled.Close, "삭제") }
                                } else Spacer(Modifier.width(48.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newMember, onValueChange = { newMember = it }, singleLine = true,
                                placeholder = { Text("동행자 이름") }, modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = newMember.isNotBlank(),
                                onClick = { members.add(newMember.trim()); newMember = "" },
                            ) { Text("추가") }
                        }
                        Text(
                            "지출 기록에는 결제한 사람의 순번이 저장되므로, 동행자는 마지막 사람만 지울 수 있어요.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (pickDates) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = start?.times(DAY_MS),
            initialSelectedEndDateMillis = end?.times(DAY_MS),
        )
        DatePickerDialog(
            onDismissRequest = { pickDates = false },
            confirmButton = {
                TextButton(onClick = {
                    start = state.selectedStartDateMillis?.div(DAY_MS)
                    end = state.selectedEndDateMillis?.div(DAY_MS) ?: start
                    pickDates = false
                }) { Text("확인") }
            },
            dismissButton = {
                TextButton(onClick = { start = null; end = null; pickDates = false }) { Text("날짜 지우기") }
            },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f), showModeToggle = false)
        }
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Suppress("unused")
private fun LocalDate.toMillis() = toEpochDay() * DAY_MS
