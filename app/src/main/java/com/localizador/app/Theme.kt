package com.localizador.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AppRed = Color(0xFFD63B2F)
val AppYellow = Color(0xFFF2B830)

private val LocatorColorScheme = lightColorScheme(
    primary = Color(0xFF1A1A1A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0F0F0),
    onPrimaryContainer = Color(0xFF1A1A1A),
    secondary = AppRed,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE8E6),
    onSecondaryContainer = Color(0xFF8B1800),
    background = Color.White,
    surface = Color.White,
    surfaceVariant = Color(0xFFF5F5F5),
    onBackground = Color(0xFF1A1A1A),
    onSurface = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF666666),
    outline = Color(0xFFE0E0E0),
)

@Composable
fun LocatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LocatorColorScheme,
        content = content
    )
}
