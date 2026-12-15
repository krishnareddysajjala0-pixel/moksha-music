package com.thraitha.granthalu.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class GranthaluAccentColors(
    val isDark: Boolean,
    val bgTop: Color,
    val surfaceAlt: Color,
    val border: Color,
    val green: Color,
    val greenSoft: Color,
    val gold: Color,
    val goldSoft: Color,
    val tabAsk: Color,
    val tabLibrary: Color,
    val tabReader: Color,
    val playerBg: Color,
    val danger: Color
)

private val DarkAccents = GranthaluAccentColors(
    isDark = true,
    bgTop = Color(0xFF1D1D22),
    surfaceAlt = Color(0xFF202026),
    border = Color(0x1FFFFFFF),
    green = Color(0xFF1DB954),
    greenSoft = Color(0x281DB954),
    gold = Color(0xFFF5B74C),
    goldSoft = Color(0x24F5B74C),
    tabAsk = Color(0xFFA78BFA),
    tabLibrary = Color(0xFFF59E0B),
    tabReader = Color(0xFF38BDF8),
    playerBg = Color(0xFF1C1C22),
    danger = Color(0xFFEF4444)
)

private val LightAccents = GranthaluAccentColors(
    isDark = false,
    bgTop = Color(0xFFFFF8EC),
    surfaceAlt = Color(0xFFEEF6F1),
    border = Color(0x210F4C30),
    green = Color(0xFF0F8A4B),
    greenSoft = Color(0xFFE3F5EC),
    gold = Color(0xFFB45309),
    goldSoft = Color(0xFFFFF5E0),
    tabAsk = Color(0xFF6D28D9),
    tabLibrary = Color(0xFFB45309),
    tabReader = Color(0xFF0369A1),
    playerBg = Color(0xFFFFFFFF),
    danger = Color(0xFFDC2626)
)

val LocalGranthaluAccents = staticCompositionLocalOf { DarkAccents }

private val MokshaDarkScheme = darkColorScheme(
    primary = Color(0xFF1DB954),
    onPrimary = Color.Black,
    primaryContainer = Color(0xFF163322),
    onPrimaryContainer = Color(0xFF7CF0A1),
    secondary = Color(0xFFF5B74C),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF362A14),
    onSecondaryContainer = Color(0xFFFBD88B),
    background = Color(0xFF121212),
    onBackground = Color.White,
    surface = Color(0xFF18181C),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF24242B),
    onSurfaceVariant = Color(0xFFB3B3BD),
    outline = Color(0x33FFFFFF),
    error = Color(0xFFEF4444)
)

private val MokshaLightScheme = lightColorScheme(
    primary = Color(0xFF0F8A4B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3F5EC),
    onPrimaryContainer = Color(0xFF0A4A21),
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF5E0),
    onSecondaryContainer = Color(0xFF5C2D03),
    background = Color(0xFFF2F7F4),
    onBackground = Color(0xFF15241E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF15241E),
    surfaceVariant = Color(0xFFF4F8F5),
    onSurfaceVariant = Color(0xFF4B5E55),
    outline = Color(0x260F4C30),
    error = Color(0xFFDC2626)
)

@Composable
fun ThraithaTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val accents = if (darkTheme) DarkAccents else LightAccents
    CompositionLocalProvider(LocalGranthaluAccents provides accents) {
        MaterialTheme(
            colorScheme = if (darkTheme) MokshaDarkScheme else MokshaLightScheme,
            content = content
        )
    }
}
