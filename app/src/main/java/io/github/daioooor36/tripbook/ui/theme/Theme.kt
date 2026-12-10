package io.github.daioooor36.tripbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * 디자인 방향: 요즘 국내 핀테크·여행 앱처럼
 * - 연회색 바탕 위에 그림자 없는 흰 카드 (둥근 모서리 24dp)
 * - 진한 글자색과 굵은 숫자, 큰 글자는 자간을 살짝 좁힘
 * - 포인트 색은 청록 하나만
 */

private val Light = lightColorScheme(
    primary = Color(0xFF0FA394),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7F5F0),
    onPrimaryContainer = Color(0xFF00382F),
    secondary = Color(0xFF4E5968),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6F6F3),
    onSecondaryContainer = Color(0xFF0B3D36),
    tertiary = Color(0xFFF2724B),
    tertiaryContainer = Color(0xFFFFE6DC),
    background = Color(0xFFF2F4F6),
    onBackground = Color(0xFF191F28),
    surface = Color(0xFFF2F4F6),
    onSurface = Color(0xFF191F28),
    onSurfaceVariant = Color(0xFF6B7684),
    surfaceVariant = Color(0xFFE5E8EB),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFB),
    surfaceContainer = Color(0xFFF2F4F6),
    surfaceContainerHigh = Color(0xFFE9ECEF),
    surfaceContainerHighest = Color(0xFFE1E5E9),
    outline = Color(0xFFB0B8C1),
    outlineVariant = Color(0xFFE5E8EB),
    inverseSurface = Color(0xFF191F28),
    inverseOnSurface = Color.White,
    error = Color(0xFFE5484D),
    errorContainer = Color(0xFFFFE5E5),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF3DD6C3),
    onPrimary = Color(0xFF00302A),
    primaryContainer = Color(0xFF0D4A43),
    onPrimaryContainer = Color(0xFFCFF7F1),
    secondary = Color(0xFFB0B8C1),
    secondaryContainer = Color(0xFF1F3B38),
    onSecondaryContainer = Color(0xFFCFF7F1),
    tertiary = Color(0xFFFF9C7A),
    tertiaryContainer = Color(0xFF5A2615),
    background = Color(0xFF101215),
    onBackground = Color(0xFFF2F4F6),
    surface = Color(0xFF101215),
    onSurface = Color(0xFFF2F4F6),
    onSurfaceVariant = Color(0xFF9EA7B2),
    surfaceVariant = Color(0xFF2A2F36),
    surfaceContainerLowest = Color(0xFF1B1F24),
    surfaceContainerLow = Color(0xFF16191D),
    surfaceContainer = Color(0xFF23272D),
    surfaceContainerHigh = Color(0xFF2A2F36),
    surfaceContainerHighest = Color(0xFF333941),
    outline = Color(0xFF5B636D),
    outlineVariant = Color(0xFF2A2F36),
    inverseSurface = Color(0xFFF2F4F6),
    inverseOnSurface = Color(0xFF191F28),
    error = Color(0xFFFF6B6B),
    errorContainer = Color(0xFF5C1D1F),
)

private val base = Typography()
private fun TextStyle.tight(weight: FontWeight) = copy(fontWeight = weight, letterSpacing = (-0.02).em)

private val AppTypography = Typography(
    displayLarge = base.displayLarge.tight(FontWeight.Bold),
    displayMedium = base.displayMedium.tight(FontWeight.Bold),
    displaySmall = base.displaySmall.tight(FontWeight.Bold),
    headlineLarge = base.headlineLarge.tight(FontWeight.Bold),
    headlineMedium = base.headlineMedium.tight(FontWeight.Bold),
    headlineSmall = base.headlineSmall.tight(FontWeight.Bold),
    titleLarge = base.titleLarge.tight(FontWeight.Bold).copy(fontSize = 21.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    bodyLarge = base.bodyLarge.copy(letterSpacing = 0.sp),
    bodyMedium = base.bodyMedium.copy(letterSpacing = 0.sp),
    bodySmall = base.bodySmall.copy(letterSpacing = 0.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    labelMedium = base.labelMedium.copy(letterSpacing = 0.sp),
    labelSmall = base.labelSmall.copy(letterSpacing = 0.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TripBookTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}

/** 금액 강조 색 (지출/환불) */
val RefundColor = Color(0xFF16A06B)
