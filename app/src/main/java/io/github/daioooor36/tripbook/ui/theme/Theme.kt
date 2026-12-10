package io.github.daioooor36.tripbook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFF0E9F92),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDF3EE),
    onPrimaryContainer = Color(0xFF00382F),
    secondary = Color(0xFF4A6360),
    secondaryContainer = Color(0xFFE2EEEC),
    tertiary = Color(0xFFE5734A),
    tertiaryContainer = Color(0xFFFFE3D8),
    background = Color(0xFFF7F9F9),
    surface = Color(0xFFF7F9F9),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F5F4),
    surfaceContainer = Color(0xFFEBF0EF),
    error = Color(0xFFD64545),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5ED9CB),
    onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005047),
    onPrimaryContainer = Color(0xFFCDF3EE),
    secondaryContainer = Color(0xFF334B48),
    tertiary = Color(0xFFFFB59A),
    tertiaryContainer = Color(0xFF6E3016),
    background = Color(0xFF101414),
    surface = Color(0xFF101414),
    surfaceContainerLowest = Color(0xFF0B0F0F),
    surfaceContainerLow = Color(0xFF181D1C),
    surfaceContainer = Color(0xFF1C2120),
)

@Composable
fun TripBookTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}

/** 금액 강조 색 (지출/환불) */
val RefundColor = Color(0xFF2E8B57)
