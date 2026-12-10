package io.github.daioooor36.tripbook.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.data.Trip
import io.github.daioooor36.tripbook.domain.Money
import io.github.daioooor36.tripbook.ui.HomeViewModel
import io.github.daioooor36.tripbook.ui.TripCard
import io.github.daioooor36.tripbook.ui.displayName
import io.github.daioooor36.tripbook.ui.readBytes
import io.github.daioooor36.tripbook.ui.trip.TripEditDialog
import io.github.daioooor36.tripbook.ui.trip.periodText
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: HomeViewModel, wide: Boolean, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    val trips by vm.trips.collectAsState()
    val message by vm.message.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<Trip?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Trip?>(null) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = context.displayName(uri)?.removeSuffix(".csv")?.removeSuffix(".CSV") ?: "가져온 여행"
            runCatching { context.readBytes(uri) }.onSuccess { bytes -> vm.importNewTrip(name, bytes, onOpen) }
        }
    }
    val launchImport = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/csv", "*/*")) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("트립북 · 여행 가계부", fontWeight = FontWeight.Bold) },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "메뉴") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("CSV로 새 여행 만들기") }, onClick = { menu = false; launchImport() })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Filled.Add, null) },
                text = { Text("새 여행") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = trips
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyHome(Modifier.padding(padding), onCreate = { creating = true }, onImport = launchImport)
            else -> LazyVerticalGrid(
                columns = GridCells.Adaptive(if (wide) 300.dp else 360.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 96.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(list, key = { it.trip.id }) { card ->
                    TripCardView(card, onClick = { onOpen(card.trip.id) }, onEdit = { editing = card.trip }, onDelete = { deleting = card.trip })
                }
            }
        }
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
    deleting?.let { trip ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("여행 삭제") },
            text = { Text("'${trip.name}' 가계부와 모든 지출 내역을 삭제할까요? 되돌릴 수 없어요. 필요하면 먼저 CSV로 내보내 두세요.") },
            confirmButton = { TextButton(onClick = { vm.deleteTrip(trip); deleting = null }) { Text("삭제", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
        )
    }
}

@Composable
private fun EmptyHome(modifier: Modifier, onCreate: () -> Unit, onImport: () -> Unit) {
    Column(
        modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("✈️", style = MaterialTheme.typography.displayMedium)
        Spacer(Modifier.height(12.dp))
        Text("첫 여행 가계부를 만들어 보세요", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text(
            "일차별로 지출을 기록하고, 환율·카테고리 통계·1/N 정산까지 한 번에 확인할 수 있어요.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = 360.dp),
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onCreate) { Text("새 여행 만들기") }
            OutlinedButton(onClick = onImport) { Text("CSV 가져오기") }
        }
    }
}

@Composable
private fun TripCardView(card: TripCard, onClick: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val trip = card.trip
    var menu by remember { mutableStateOf(false) }
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 18.dp, end = 4.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(top = 8.dp)) {
                    status(trip)?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                    Text(trip.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "여행 메뉴") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("여행 정보 수정") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("삭제", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            Text(
                periodText(trip) ?: "날짜 미정",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.Bottom) {
                Text("${card.count}건 · ${trip.currencies.joinToString(" ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text(Money.krw(card.totalKrw), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
