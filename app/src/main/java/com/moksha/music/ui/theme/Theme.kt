package com.moksha.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MidnightBgTop = Color(0xFF141126)
val MidnightBgBottom = Color(0xFF0A0C12)
val LightBgTop = Color(0xFFEDE9FE)
val LightBgBottom = Color(0xFFF8FAFC)

val GlassSurface = Color(0xFF171A26)
val GlassSurfaceElevated = Color(0xFF222638)
val AccentViolet = Color(0xFF9D7BFF)
val AccentVioletLight = Color(0xFF6D28D9)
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

private val LightColors = lightColorScheme(
    primary = AccentVioletLight,
    onPrimary = Color.White,
    secondary = Color(0xFF0891B2),
    tertiary = Color(0xFFD97706),
    background = LightBgBottom,
    surface = Color.White,
    surfaceVariant = Color(0xFFEEF2FF),
    onBackground = Color(0xFF0F172A),
    onSurface = Color(0xFF0F172A),
    onSurfaceVariant = Color(0xFF475569)
)

@Composable
fun MokshaMusicTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
