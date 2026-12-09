package com.museholder.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PurplePrimary = Color(0xFF6C4CF1)
private val PurpleSecondary = Color(0xFF9B7FF5)
private val DarkBackground = Color(0xFF14121A)
private val DarkSurface = Color(0xFF1E1B29)

private val LightColors = lightColorScheme(
    primary = PurplePrimary,
    secondary = PurpleSecondary,
    tertiary = Color(0xFF2EC4B6)
)

private val DarkColors = darkColorScheme(
    primary = PurpleSecondary,
    secondary = PurplePrimary,
    tertiary = Color(0xFF2EC4B6),
    background = DarkBackground,
    surface = DarkSurface
)

@Composable
fun MuseHolderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
