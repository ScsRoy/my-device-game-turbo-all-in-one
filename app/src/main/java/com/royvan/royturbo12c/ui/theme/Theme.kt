package com.royvan.royturbo12c.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

val DarkBg = Color(0xFF0D1117)
val CardBg = Color(0xFF161B22)
val CardBorder = Color(0xFF28303D)
val TurboOrange = Color(0xFFFF6D00)
val TurboGreen = Color(0xFF00E676)
val TextPrimary = Color(0xFFF0F6FC)
val TextSecondary = Color(0xFF8B949E)

// Warna aksen dinamis — berubah mengikuti ThemePrefs (Neon Cyan / Crimson / Gold)
private var accentColorState by mutableStateOf(Color(0xFF00E5FF))
val TurboCyan: Color get() = accentColorState

fun setTurboAccentColor(color: Color) {
    accentColorState = color
}

private val RoyTurboColorScheme = darkColorScheme(
    primary = Color(0xFF00E5FF),
    secondary = TurboOrange,
    tertiary = TurboGreen,
    background = DarkBg,
    surface = CardBg,
    onPrimary = Color(0xFF001F24),
    onSecondary = Color.White,
    onBackground = TextPrimary,
    onSurface = TextPrimary
)

@Composable
fun RoyTurbo12CTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RoyTurboColorScheme,
        content = content
    )
}
