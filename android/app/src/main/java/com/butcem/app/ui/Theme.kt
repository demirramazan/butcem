package com.butcem.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Indigo = Color(0xFF4F46E5)
val Violet = Color(0xFF7C3AED)
val GoodGreen = Color(0xFF16A34A)
val WarnAmber = Color(0xFFD97706)
val BadRed = Color(0xFFDC2626)

private val LightColors = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E2FF),
    onPrimaryContainer = Color(0xFF1E1A5C),
    secondary = Violet,
    secondaryContainer = Color(0xFFE4E2FF),
    onSecondaryContainer = Color(0xFF1E1A5C),
    background = Color(0xFFF4F5FB),
    onBackground = Color(0xFF151829),
    surface = Color(0xFFF4F5FB),
    onSurface = Color(0xFF151829),
    onSurfaceVariant = Color(0xFF6B7088),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFF7F7FC),
    surfaceContainerHighest = Color(0xFFEEF0F8),
    outlineVariant = Color(0xFFE6E8F2),
    error = BadRed,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9D98FF),
    onPrimary = Color(0xFF14123A),
    primaryContainer = Color(0xFF2E2A66),
    onPrimaryContainer = Color(0xFFE4E2FF),
    secondary = Color(0xFFB79CFF),
    secondaryContainer = Color(0xFF2E2A66),
    onSecondaryContainer = Color(0xFFE4E2FF),
    background = Color(0xFF0E1020),
    onBackground = Color(0xFFECEEFB),
    surface = Color(0xFF0E1020),
    onSurface = Color(0xFFECEEFB),
    onSurfaceVariant = Color(0xFF9094AD),
    surfaceContainerLowest = Color(0xFF181B2E),
    surfaceContainerLow = Color(0xFF181B2E),
    surfaceContainer = Color(0xFF181B2E),
    surfaceContainerHigh = Color(0xFF202339),
    surfaceContainerHighest = Color(0xFF272B45),
    outlineVariant = Color(0xFF272B45),
    error = Color(0xFFF87171),
)

@Composable
fun ButcemTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
}
