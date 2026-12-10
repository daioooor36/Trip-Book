package io.github.daioooor36.tripbook.ui.trip

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.daioooor36.tripbook.data.CoverStore
import io.github.daioooor36.tripbook.data.Trip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CoverGradients = listOf(
    listOf(Color(0xFF14B8A6), Color(0xFF0E7490)),
    listOf(Color(0xFFF59E42), Color(0xFFE5534B)),
    listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)),
    listOf(Color(0xFF22C55E), Color(0xFF0EA5E9)),
    listOf(Color(0xFFEC4899), Color(0xFFF97316)),
    listOf(Color(0xFF64748B), Color(0xFF334155)),
)

/** 여행 썸네일. 사진이 없으면 여행 이름으로 고른 그라데이션 */
@Composable
fun CoverImage(trip: Trip, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val name = trip.coverImage
    val bitmap by produceState<ImageBitmap?>(null, name) {
        value = if (name == null) null else withContext(Dispatchers.IO) {
            runCatching { CoverStore.load(context, name)?.asImageBitmap() }.getOrNull()
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(bmp, contentDescription = "${trip.name} 사진", contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        val colors = CoverGradients[Math.floorMod(trip.name.hashCode(), CoverGradients.size)]
        Box(modifier.background(Brush.linearGradient(colors)), contentAlignment = Alignment.TopEnd) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Rounded.Flight, contentDescription = null,
                tint = Color.White.copy(alpha = 0.16f),
                modifier = Modifier.size(150.dp).offset(x = 28.dp, y = (-18).dp)
                    .rotate(35f),
            )
        }
    }
}

private val MemberColors = listOf(
    Color(0xFF0E9F92), Color(0xFFE5734A), Color(0xFF6366F1), Color(0xFFEC4899),
    Color(0xFF22A06B), Color(0xFFCA8A04), Color(0xFF0EA5E9), Color(0xFF9333EA),
)

fun memberColor(index: Int): Color = MemberColors[Math.floorMod(index, MemberColors.size)]

/**
 * 동행자 동그라미. selected면 색을 채우고 체크 표시.
 * badge: 동그라미 아래 작은 글자 (예: 부담액)
 */
@Composable
fun MemberAvatar(
    name: String,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
    badge: String? = null,
    size: Int = 52,
) {
    val color = memberColor(index)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.width((size + 20).dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(size.dp).clip(CircleShape)
                    .background(if (selected) color else color.copy(alpha = 0.12f))
                    .border(2.dp, if (selected) color else color.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name.take(1).ifEmpty { "?" },
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    color = if (selected) Color.White else color,
                )
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(18.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface).border(1.5.dp, color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("✓", style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold) }
            }
        }
        Text(
            name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
        if (badge != null) {
            Text(badge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** '+ 동행자' 동그라미 */
@Composable
fun AddMemberAvatar(onClick: () -> Unit, size: Int = 52) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.width((size + 20).dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
    ) {
        Box(
            Modifier.size(size.dp).clip(CircleShape)
                .border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Text("동행자", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 가져온 CSV의 사람 중 누가 '나'인지 고르는 대화상자 (트리플 CSV는 '나' 대신 실명을 쓴다) */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun WhoIsMeDialog(people: List<String>, hint: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var picked by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(people.firstOrNull()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("누가 '나'인가요?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(hint, style = MaterialTheme.typography.bodyMedium)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    people.forEachIndexed { i, name ->
                        MemberAvatar(name, i, selected = picked == name, onClick = { picked = name })
                    }
                }
                Text(
                    "고른 사람이 '나'(0번)가 되어 '내 비용만 보기'와 정산 기준이 돼요.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = picked != null, onClick = { picked?.let(onPick) }) { Text("확인") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

// ---------------- 공통 디자인 요소 ----------------

/** 그림자 없는 흰 카드 (연회색 바탕 위) */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    padding: androidx.compose.ui.unit.Dp = 20.dp,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** 카드 제목 + 오른쪽 보조 */
@Composable
fun SectionTitle(title: String, trailing: (@Composable () -> Unit)? = null) {
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** 알약 모양 선택 버튼 (선택 = 진한 바탕) */
@Composable
fun PillChip(label: String, selected: Boolean, onClick: () -> Unit, leading: String? = null) {
    val bg = if (selected) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.surfaceContainerLowest
    val fg = if (selected) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurfaceVariant
    androidx.compose.foundation.layout.Row(
        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(bg).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Text(leading + " ", style = MaterialTheme.typography.labelLarge)
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
    }
}

/** 사진 위에 얹는 반투명 칩 */
@Composable
fun GlassChip(text: String, modifier: Modifier = Modifier, strong: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Color.White,
        fontWeight = if (strong) FontWeight.Bold else FontWeight.Medium,
        modifier = modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(if (strong) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.28f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** 여행 사진(없으면 그라데이션)을 깔고 글자를 흰색으로 올리는 큰 카드 */
@Composable
fun CoverHero(
    trip: Trip,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Box(modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)) {
        CoverImage(trip, Modifier.matchParentSize())
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.10f), 1f to Color.Black.copy(alpha = 0.62f))
            )
        )
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Color.White) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }
}
