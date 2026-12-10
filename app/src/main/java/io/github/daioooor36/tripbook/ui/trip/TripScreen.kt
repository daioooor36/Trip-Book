package io.github.daioooor36.tripbook.ui.trip

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.domain.Category
import io.github.daioooor36.tripbook.ui.TripViewModel
import io.github.daioooor36.tripbook.ui.readBytes
import io.github.daioooor36.tripbook.ui.writeText

enum class TripTab(val label: String, val emoji: String) {
    LEDGER("가계부", "📒"),
    STATS("통계", "📊"),
    SETTLE("1/N 정산", "🤝"),
    CALC("환율", "💱"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(vm: TripViewModel, wide: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val draft by vm.draft.collectAsState()
    val message by vm.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(TripTab.LEDGER) }
    var myOnly by rememberSaveable { mutableStateOf(false) }
    var categoryFilter by rememberSaveable { mutableStateOf<Category?>(null) }
    var editTrip by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<ByteArray?>(null) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv { csv -> runCatching { context.writeText(uri, csv) } }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { context.readBytes(uri) }.onSuccess { pendingImport = it }
    }

    // 접힌 화면에서 입력 중이면 뒤로가기 = 입력 닫기
    BackHandler(enabled = draft != null && !wide) { vm.closeDraft() }
    BackHandler(enabled = draft == null || wide) { vm.closeDraft(); onBack() }

    val s = state ?: return
    val trip = s.trip

    // ----- 접힌 화면: 입력 폼은 전체 화면 -----
    if (!wide && draft != null) {
        ExpenseEditor(
            draft = draft!!, trip = trip, expenses = s.expenses, embedded = false,
            onChange = vm::updateDraft, onSave = { vm.saveDraft(it) }, onDelete = vm::deleteDraftExpense, onClose = vm::closeDraft,
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { vm.closeDraft(); onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "여행 목록") } },
                title = {
                    Column {
                        Text(trip.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        periodText(trip)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                },
                actions = {
                    IconButton(onClick = { editTrip = true }) { Icon(Icons.Filled.Edit, "여행 정보") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "메뉴") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("CSV로 내보내기") }, onClick = { menu = false; exportLauncher.launch("${trip.name}.csv") })
                            DropdownMenuItem(text = { Text("CSV 가져오기") }, onClick = {
                                menu = false
                                importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/csv", "*/*"))
                            })
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!wide) NavigationBar {
                TripTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Text(t.emoji, style = MaterialTheme.typography.titleMedium) },
                        label = { Text(t.label) },
                    )
                }
            }
        },
        floatingActionButton = {
            if (!wide && tab == TripTab.LEDGER) {
                ExtendedFloatingActionButton(onClick = { vm.newDraft() }, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("지출 추가") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Row(Modifier.padding(padding).fillMaxSize()) {
            if (wide) {
                NavigationRail(
                    header = {
                        FloatingActionButton(onClick = { tab = TripTab.LEDGER; vm.newDraft() }) { Icon(Icons.Filled.Add, "지출 추가") }
                        Spacer(Modifier.height(8.dp))
                    },
                ) {
                    TripTab.entries.forEach { t ->
                        NavigationRailItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { Text(t.emoji, style = MaterialTheme.typography.titleMedium) },
                            label = { Text(t.label) },
                        )
                    }
                }
                VerticalDivider()
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    TripTab.LEDGER -> if (wide) {
                        Row(Modifier.fillMaxSize()) {
                            LedgerList(
                                trip = trip, expenses = s.expenses, myOnly = myOnly, onMyOnly = { myOnly = it },
                                category = categoryFilter, onCategory = { categoryFilter = it },
                                selectedId = draft?.id, onClick = vm::edit, onAddForDay = { vm.newDraft(it) },
                                modifier = Modifier.weight(1.1f),
                            )
                            VerticalDivider()
                            Surface(Modifier.weight(1f).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                                val d = draft
                                if (d != null) ExpenseEditor(
                                    draft = d, trip = trip, expenses = s.expenses, embedded = true,
                                    onChange = vm::updateDraft, onSave = { vm.saveDraft(it) }, onDelete = vm::deleteDraftExpense, onClose = vm::closeDraft,
                                ) else SidePanelSummary(trip, s.expenses, onAdd = { vm.newDraft() })
                            }
                        }
                    } else LedgerList(
                        trip = trip, expenses = s.expenses, myOnly = myOnly, onMyOnly = { myOnly = it },
                        category = categoryFilter, onCategory = { categoryFilter = it },
                        selectedId = null, onClick = vm::edit, onAddForDay = { vm.newDraft(it) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    TripTab.STATS -> StatsPane(trip, s.expenses, wide)
                    TripTab.SETTLE -> SettlementPane(trip, s.expenses, wide, onEditMembers = { editTrip = true })
                    TripTab.CALC -> CalculatorPane(trip, vm, wide)
                }
            }
        }
    }

    if (editTrip) {
        TripEditDialog(initial = trip, wide = wide, onDismiss = { editTrip = false }, onSave = { vm.updateTrip(it); editTrip = false })
    }

    pendingImport?.let { bytes ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("CSV 가져오기") },
            text = { Text("기존 지출 ${s.expenses.size}건에 추가할까요, 아니면 기존 내역을 지우고 CSV 내용으로 바꿀까요?") },
            confirmButton = { TextButton(onClick = { vm.importCsv(bytes, replace = false); pendingImport = null }) { Text("추가") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingImport = null }) { Text("취소") }
                    TextButton(onClick = { vm.importCsv(bytes, replace = true); pendingImport = null }) {
                        Text("바꾸기", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }
}

@Composable
internal fun ThinDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
