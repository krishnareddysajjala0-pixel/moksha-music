package com.moksha.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MidnightBgTop = Color(0xFF141126)
val MidnightBgBottom = Color(0xFF0A0C12)
val GlassSurface = Color(0xFF171A26)
val GlassSurfaceElevated = Color(0xFF222638)
val AccentViolet = Color(0xFF9D7BFF)
val AccentGold = Color(0xFFF5B74C)
val AccentCyan = Color(0xFF22D3EE)

private val DarkColors = darkColorScheme(
    primary = AccentViolet,
    onPrimary = Color.White,
    secondary = AccentCyan,
    tertiary = AccentGold,
    background = MidnightBgBottom,
    surface = GlassSurface,
    surfaceVariant = GlassSurfaceElevated,
    onBackground = Color(0xFFF8FAFC),
    onSurface = Color(0xFFF8FAFC),
    onSurfaceVariant = Color(0xFFA1A7B8)
)

@Composable
fun MokshaMusicTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
