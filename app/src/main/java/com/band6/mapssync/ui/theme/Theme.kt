package com.band6.mapssync.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0F172A)
val SurfaceDark = Color(0xFF1E293B)
val SurfaceElevated = Color(0xFF263449)
val BorderSubtle = Color(0x3394A3B8)
val AccentGreen = Color(0xFF22C55E)
val AccentInfo = Color(0xFF38BDF8)
val AccentWarning = Color(0xFFF59E0B)
val AccentDanger = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF8FAFC)
val TextMuted = Color(0xFF94A3B8)

private val Band6ColorScheme = darkColorScheme(
    primary = AccentGreen,
    onPrimary = Color(0xFF052E16),
    secondary = AccentInfo,
    onSecondary = Color(0xFF082F49),
    tertiary = AccentWarning,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextMuted,
    error = AccentDanger,
    onError = Color.White,
    outline = BorderSubtle
)

@Composable
fun Band6MapsSyncTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Band6ColorScheme,
        content = content
    )
}
