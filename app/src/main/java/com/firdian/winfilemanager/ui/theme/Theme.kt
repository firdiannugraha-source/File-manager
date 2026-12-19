package com.firdian.winfilemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val WinBlue = Color(0xFF0067C0)
val WinLightBg = Color(0xFFF3F3F3)
val WinLightSurface = Color(0xFFFFFFFF)
val WinDarkBg = Color(0xFF202020)
val WinDarkSurface = Color(0xFF2B2B2B)

private val LightColors = lightColorScheme(
    primary = WinBlue,
    background = WinLightBg,
    surface = WinLightSurface,
    onBackground = Color(0xFF1A1A1A),
    onSurface = Color(0xFF1A1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60CDFF),
    background = WinDarkBg,
    surface = WinDarkSurface,
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF)
)

@Composable
fun WinFileManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
