package io.github.daioooor36.tripbook.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.data.CoverStore
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.ui.BusyOverlay
import io.github.daioooor36.tripbook.ui.HomeViewModel
import io.github.daioooor36.tripbook.ui.IMPORT_MIME_TYPES
import io.github.daioooor36.tripbook.ui.TripCard
import io.github.daioooor36.tripbook.ui.readDocument
import io.github.daioooor36.tripbook.ui.trip.CoverImage
import io.github.daioooor36.tripbook.ui.trip.GlassChip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.MoreVert
import io.github.daioooor36.tripbook.ui.trip.TripEditDialog
import io.github.daioooor36.tripbook.ui.trip.WhoIsMeDialog
import io.github.daioooor36.tripbook.ui.trip.periodText
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: HomeViewModel, wide: Boolean, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    val trips by vm.trips.collectAsState()
    val message by vm.message.collectAsState()
    val busy by vm.busy.collectAsState()
    val pending by vm.pending.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Trip?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Trip?>(null) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    // 여러 파일을 한 번에 고를 수 있다 (트리플 CSV 여러 개 → 여행 여러 개)
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importFiles(uris.map { uri -> { context.readDocument(uri) } }, onOpen)
    }
    val launchImport = { importLauncher.launch(IMPORT_MIME_TYPES) }

    Box {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { creating = true },
                    icon = { Icon(Icons.Rounded.Add, null) },
                    text = { Text("새 여행", fontWeight = FontWeight.Bold) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(50),
                )
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            val list = trips
            val header: @Composable () -> Unit = {
                HomeHeader(
                    list.orEmpty(), menu = menu, onMenu = { menu = it },
                    onImport = { menu = false; launchImport() },
                )
            }
            when {
                list == null -> Unit
                list.isEmpty() -> Column(Modifier.padding(padding)) {
                    header()
                    EmptyHome(Modifier.weight(1f), onCreate = { creating = true }, onImport = launchImport)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (wide) 300.dp else 360.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    item(key = "header", span = { GridItemSpan(maxLineSpan) }) { header() }
                    items(list, key = { it.trip.id }) { card ->
                        TripCardView(card, onClick = { onOpen(card.trip.id) }, onEdit = { editing = card.trip }, onDelete = { deleting = card.trip })
                    }
                }
            }
        }
        BusyOverlay(busy)
    }

    if (creating || editing != null) {
        TripEditDialog(
            initial = editing,
            wide = wide,
            onDismiss = { creating = false; editing = null },
            onSave = { trip ->
                val isNew = trip.id == 0L
                vm.saveTrip(trip) { id -> if (isNew) onOpen(id) }
                creating = false; editing = null
            },
        )
    }
    pending?.let { p ->
        WhoIsMeDialog(
            people = p.people,
            hint = "트리플 가계부에는 '나' 대신 이름이 적혀 있어요. 이 중 본인을 골라 주세요.",
            onPick = vm::confirmPending,
            onDismiss = vm::cancelPending,
        )
    }
    deleting?.let { trip ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("여행 삭제") },
            text = { Text("'${trip.name}' 가계부와 모든 지출 내역을 삭제할까요? 되돌릴 수 없어요. 필요하면 먼저 CSV로 내보내 두세요.") },
            confirmButton = {
                TextButton(onClick = { vm.deleteTrip(trip) { CoverStore.delete(context, it) }; deleting = null }) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun EmptyHome(modifier: Modifier, onCreate: () -> Unit, onImport: () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Luggage, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp)) }
        Spacer(Modifier.height(12.dp))
        Text("첫 여행 가계부를 만들어 보세요", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "일차별로 지출을 기록하고, 환율·카테고리 통계·1/N 정산까지 한 번에 확인할 수 있어요. 트리플에서 내보낸 CSV나 NOL에서 받은 엑셀도 가져올 수 있어요.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 380.dp),
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onCreate) { Text("새 여행 만들기") }
            OutlinedButton(onClick = onImport) { Text("CSV·엑셀 가져오기") }
        }
    }
}

@Composable
private fun HomeHeader(list: List<TripCard>, menu: Boolean, onMenu: (Boolean) -> Unit, onImport: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 6.dp, end = 0.dp, top = 12.dp, bottom = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("트립북", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { onMenu(true) }) { Icon(Icons.Rounded.MoreVert, "메뉴") }
                DropdownMenu(expanded = menu, onDismissRequest = { onMenu(false) }) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.FileOpen, null) },
                        text = { Text("CSV·엑셀로 여행 가져오기") },
                        onClick = onImport,
                    )
                }
            }
        }
        Text("내 여행", style = MaterialTheme.typography.headlineMedium)
        if (list.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "여행 ${list.size}개 · 지출 ${list.sumOf { it.count }}건 · 총 ${Money.krw(list.sumOf { it.totalKrw })}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TripCardView(card: TripCard, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val trip = card.trip
    var menu by remember { mutableStateOf(false) }
    // 사진을 꽉 채운 카드. 글자는 아래쪽 어두운 그라데이션 위에 흰색으로
    Box(
        Modifier.fillMaxWidth().height(208.dp).clip(RoundedCornerShape(28.dp)).clickable(onClick = onClick)
    ) {
        CoverImage(trip, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.25f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.66f))
            )
        )
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            status(trip)?.let { GlassChip(it, strong = true) }
            Spacer(Modifier.weight(1f))
            Box {
                IconButton(
                    onClick = { menu = true },
                    colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                ) { Icon(Icons.Rounded.MoreVert, "여행 메뉴") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(leadingIcon = { Icon(Icons.Rounded.Edit, null) }, text = { Text("여행 정보·사진 수정") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                        text = { Text("삭제", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                trip.name,
                style = MaterialTheme.typography.headlineSmall, color = Color.White,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                periodText(trip) ?: "날짜 미정",
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip("${card.count}건")
                if (trip.members.size > 1) GlassChip("${trip.members.size}명")
                trip.currencies.filter { it != "KRW" }.take(2).forEach { GlassChip(it) }
                Spacer(Modifier.weight(1f))
                Text(Money.krw(card.totalKrw), style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
        }
    }
}

private fun status(trip: Trip): String? {
    val s = trip.startDate ?: return null
    val today = LocalDate.now().toEpochDay()
    val e = trip.endDate ?: s
    return when {
        today < s -> "D-${s - today}"
        today <= e -> "여행 중 · ${today - s + 1}일차"
        else -> null
    }
}

