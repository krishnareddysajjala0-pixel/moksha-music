package com.moksha.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Spotify-inspired palette
val MidnightBgTop = Color(0xFF1E1E1E)
val MidnightBgBottom = Color(0xFF121212)
val LightBgTop = Color(0xFFF3F4F6)
val LightBgBottom = Color(0xFFFFFFFF)

val GlassSurface = Color(0xFF181818)
val GlassSurfaceElevated = Color(0xFF282828)
val SpotifyGreen = Color(0xFF1DB954)
val AccentViolet = SpotifyGreen
val AccentGold = Color(0xFF1ED760)
val AccentCyan = Color(0xFF1DB954)

private val DarkColors = darkColorScheme(
    primary = SpotifyGreen,
    onPrimary = Color.Black,
    secondary = Color(0xFF1ED760),
    tertiary = Color(0xFFB3B3B3),
    background = MidnightBgBottom,
    surface = GlassSurface,
    surfaceVariant = GlassSurfaceElevated,
    onBackground = Color.White,
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFB3B3B3)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF169C46),
    onPrimary = Color.White,
    secondary = SpotifyGreen,
    tertiary = Color(0xFF535353),
    background = LightBgBottom,
    surface = Color(0xFFF8F9FA),
    surfaceVariant = Color(0xFFEAECEF),
    onBackground = Color(0xFF121212),
    onSurface = Color(0xFF121212),
    onSurfaceVariant = Color(0xFF535353)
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
