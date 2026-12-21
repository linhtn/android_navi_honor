package com.band6.gnav.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0B1120)
val SurfaceDark = Color(0xFF141D2F)
val SurfaceElevated = Color(0xFF1E293B)
val BorderSubtle = Color(0x3394A3B8)
val AccentEmerald = Color(0xFF10B981)
val AccentCyan = Color(0xFF38BDF8)
val AccentWarning = Color(0xFFF59E0B)
val AccentDanger = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF8FAFC)
val TextMuted = Color(0xFF94A3B8)

private val GNavColorScheme = darkColorScheme(
    primary = AccentEmerald,
    onPrimary = Color(0xFF022C22),
    secondary = AccentCyan,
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
fun Band6GNavTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GNavColorScheme,
        content = content
    )
}
