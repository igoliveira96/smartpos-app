package com.igorgoulart.smartpos.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = lightColorScheme(
    primary = WindowsBlue,
    onPrimary = Color.White,
    background = WindowBackground,
    onBackground = Ink,
    surface = WindowBackground,
    onSurface = Ink,
    onSurfaceVariant = MutedInk,
    error = Color(0xFFB3261E)
)

@Composable
fun SmartPOSTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = Typography, content = content)
}
