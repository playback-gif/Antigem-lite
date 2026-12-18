package com.antigem.lite.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B1020)
val SurfaceDark = Color(0xFF131B31)
val SurfaceElevated = Color(0xFF1C2747)
val AccentCyan = Color(0xFF38BDF8)
val AccentGold = Color(0xFFFBBF24)
val AccentGreen = Color(0xFF34D399)
val AccentRed = Color(0xFFF87171)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val DarkPalette = darkColorScheme(
    primary = AccentCyan,
    onPrimary = Color(0xFF06131F),
    secondary = AccentGold,
    onSecondary = Color(0xFF1F1600),
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,
    error = AccentRed
)

@Composable
fun AntiGemLiteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
