package com.firdian.winfilemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

val WinBlue = Color(0xFF0067C0)
val WinLightBg = Color(0xFFF3F3F3)
val WinLightSurface = Color(0xFFFFFFFF)
val WinDarkBg = Color(0xFF202020)
val WinDarkSurface = Color(0xFF2B2B2B)

private val LightColors = lightColorScheme(
    primary = WinBlue,
    onPrimary = Color(0xFFFFFFFF),
    background = WinLightBg,
    surface = WinLightSurface,
    surfaceVariant = Color(0xFFE6E9EE),
    onBackground = Color(0xFF1A1A1A),
    onSurface = Color(0xFF1A1A1A),
    onSurfaceVariant = Color(0xFF4A4A4A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60CDFF),
    onPrimary = Color(0xFF002D4B),
    background = WinDarkBg,
    surface = WinDarkSurface,
    surfaceVariant = Color(0xFF353535),
    onBackground = Color(0xFFF3F3F3),
    onSurface = Color(0xFFF3F3F3),
    onSurfaceVariant = Color(0xFFCCCCCC)
)

@Composable
fun WinFileManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val scheme = if (darkTheme) DarkColors else LightColors
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
            content()
        }
    }
}
