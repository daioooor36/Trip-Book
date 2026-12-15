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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.daioooor36.tripbook.ui.TripViewModel
import io.github.daioooor36.tripbook.ui.BusyOverlay
import io.github.daioooor36.tripbook.ui.IMPORT_MIME_TYPES
import io.github.daioooor36.tripbook.ui.TripShareDialog
import io.github.daioooor36.tripbook.ui.readDocument
import io.github.daioooor36.tripbook.ui.writeText

enum class TripTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    LEDGER("가계부", Icons.AutoMirrored.Outlined.ReceiptLong, Icons.AutoMirrored.Rounded.ReceiptLong),
    STATS("통계", Icons.Outlined.PieChart, Icons.Rounded.PieChart),
    SETTLE("1/N 정산", Icons.Outlined.Handshake, Icons.Rounded.Handshake),
    CALC("환율", Icons.Outlined.CurrencyExchange, Icons.Rounded.CurrencyExchange),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripScreen(vm: TripViewModel, wide: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    val state by vm.state.collectAsState()
    val draft by vm.draft.collectAsState()
    val message by vm.message.collectAsState()
    val busy by vm.busy.collectAsState()
    val pending by vm.pending.collectAsState()
    val snackbar = remember { SnackbarHostState() }

    var tab by rememberSaveable { mutableStateOf(TripTab.LEDGER) }
    var myOnly by rememberSaveable { mutableStateOf(false) }
    var categoryFilter by rememberSaveable { mutableStateOf<Category?>(null) }
    var editTrip by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var sharing by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); vm.consumeMessage() } }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv { csv -> context.writeText(uri, csv) }
    }
    var importUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri = uri
    }

    // 접힌 화면에서 입력 중이면 뒤로가기 = 입력 닫기
    BackHandler(enabled = draft != null && !wide) { vm.closeDraft() }
    BackHandler(enabled = draft == null || wide) { vm.closeDraft(); onBack() }

    val s = state ?: return
    val trip = s.trip

    if (sharing) TripShareDialog(s, onDismiss = { sharing = false })

    // ----- 접힌 화면: 입력 폼은 전체 화면 -----
    if (!wide && draft != null) {
        ExpenseEditor(
            draft = draft!!, trip = trip, expenses = s.expenses, embedded = false,
            onChange = vm::updateDraft, onSave = { vm.saveDraft(it) }, onDelete = vm::deleteDraftExpense, onClose = vm::closeDraft,
            onAddMember = { vm.addMember(it) },
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = { vm.closeDraft(); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "여행 목록") } },
                title = {
                    Text(
                        if (tab == TripTab.LEDGER) trip.name else "${trip.name} · ${tab.label}",
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(onClick = { editTrip = true }) { Icon(Icons.Rounded.Tune, "여행 정보·동행자") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "메뉴") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("읽기 전용 초대 링크") },
                                onClick = { menu = false; sharing = true },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                text = { Text("CSV로 내보내기") }, onClick = { menu = false; exportLauncher.launch("${trip.name}.csv") },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.FileUpload, null) },
                                text = { Text("CSV·엑셀 가져오기") },
                                onClick = { menu = false; importLauncher.launch(IMPORT_MIME_TYPES) },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (!wide) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
                TripTab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t, onClick = { tab = t },
                        icon = { Icon(if (tab == t) t.selectedIcon else t.icon, null) },
                        label = { Text(t.label, fontWeight = if (tab == t) FontWeight.Bold else FontWeight.Medium) },
                        colors = navColors(),
                    )
                }
            }
        },
        floatingActionButton = {
            if (!wide && tab == TripTab.LEDGER) {
                ExtendedFloatingActionButton(
                    onClick = { vm.newDraft() },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("지출 추가", fontWeight = FontWeight.Bold) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(50),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Row(Modifier.padding(padding).fillMaxSize()) {
            if (wide) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.background,
                    header = {
                        FloatingActionButton(
                            onClick = { tab = TripTab.LEDGER; vm.newDraft() },
                            containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary,
                            shape = RoundedCornerShape(18.dp),
                        ) { Icon(Icons.Rounded.Add, "지출 추가") }
                        Spacer(Modifier.height(12.dp))
                    },
                ) {
                    TripTab.entries.forEach { t ->
                        NavigationRailItem(
                            selected = tab == t, onClick = { tab = t },
                            icon = { Icon(if (tab == t) t.selectedIcon else t.icon, null) },
                            label = { Text(t.label, fontWeight = if (tab == t) FontWeight.Bold else FontWeight.Medium) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (tab) {
                    TripTab.LEDGER -> if (wide) {
                        Row(Modifier.fillMaxSize()) {
                            LedgerList(
                                trip = trip, expenses = s.expenses, myOnly = myOnly, onMyOnly = { myOnly = it },
                                category = categoryFilter, onCategory = { categoryFilter = it },
                                selectedId = draft?.id, onClick = vm::edit, onAddForDay = { vm.newDraft(it) },
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                Modifier.weight(1.08f).fillMaxHeight().padding(top = 4.dp, end = 12.dp, bottom = 12.dp)
                                    .clip(MaterialTheme.shapes.extraLarge),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            ) {
                                val d = draft
                                if (d != null) ExpenseEditor(
                                    draft = d, trip = trip, expenses = s.expenses, embedded = true,
                                    onChange = vm::updateDraft, onSave = { vm.saveDraft(it) }, onDelete = vm::deleteDraftExpense, onClose = vm::closeDraft,
                                    onAddMember = { vm.addMember(it) },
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
                    TripTab.SETTLE -> SettlementPane(
                        trip, s.expenses, wide,
                        onEditMembers = { editTrip = true },
                        onShare = { text ->
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, text)
                            }
                            context.startActivity(android.content.Intent.createChooser(send, "정산 결과 보내기"))
                        },
                    )
                    TripTab.CALC -> CalculatorPane(trip, vm, wide)
                }
            }
        }
    }

    if (editTrip) {
        TripEditDialog(
            initial = trip, wide = wide,
            onDismiss = { editTrip = false },
            onSave = { vm.updateTrip(it); editTrip = false },
            onRemoveMember = { index, done -> vm.removeMember(index, done) },
        )
    }

    importUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { importUri = null },
            title = { Text("CSV·엑셀 가져오기") },
            text = { Text("기존 지출 ${s.expenses.size}건에 추가할까요, 아니면 기존 내역을 지우고 파일 내용으로 바꿀까요?") },
            confirmButton = { TextButton(onClick = { vm.importFile({ context.readDocument(uri) }, replace = false); importUri = null }) { Text("추가") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { importUri = null }) { Text("취소") }
                    TextButton(onClick = { vm.importFile({ context.readDocument(uri) }, replace = true); importUri = null }) {
                        Text("바꾸기", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
        )
    }
    pending?.let { p ->
        WhoIsMeDialog(
            people = p.people,
            hint = "이 여행의 '${trip.members.first()}'에 해당하는 사람을 골라 주세요.",
            onPick = vm::confirmPending,
            onDismiss = vm::cancelPending,
        )
    }
    BusyOverlay(busy)
}

@Composable
private fun navColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    selectedTextColor = MaterialTheme.colorScheme.onSurface,
    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
internal fun ThinDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
