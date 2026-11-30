package com.worktime.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 加班用的琥珀色（深色模式較亮） */
val LocalAmber = staticCompositionLocalOf { Color(0xFFB45309) }

private val LightColors = lightColorScheme(
    primary = Color(0xFF3451D1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE8ECFB),
    onPrimaryContainer = Color(0xFF1E2F80),
    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF151821),
    surface = Color.White,
    onSurface = Color(0xFF151821),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF5B6170),
    outline = Color(0xFFDADDE3),
    error = Color(0xFFB42318),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8A9DF5),
    onPrimary = Color(0xFF0E1014),
    primaryContainer = Color(0xFF1F2742),
    onPrimaryContainer = Color(0xFFD5DCFB),
    background = Color(0xFF0E1014),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF181B22),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF232731),
    onSurfaceVariant = Color(0xFFA3A9B6),
    outline = Color(0xFF353A45),
    error = Color(0xFFFF8A80),
)

@Composable
fun WorkTimeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalAmber provides if (dark) Color(0xFFF0A350) else Color(0xFFB45309)) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}
