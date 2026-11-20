package com.wiskey.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val WiskeyDarkColorScheme = darkColorScheme(
    primary = WiskeyTextPrimary,
    onPrimary = WiskeyBlack,
    primaryContainer = WiskeySurface3,
    onPrimaryContainer = WiskeyTextPrimary,
    secondary = WiskeyTextSecondary,
    onSecondary = WiskeyBlack,
    secondaryContainer = WiskeySurface2,
    onSecondaryContainer = WiskeyTextPrimary,
    background = WiskeyBlack,
    onBackground = WiskeyTextPrimary,
    surface = WiskeySurface1,
    onSurface = WiskeyTextPrimary,
    surfaceVariant = WiskeySurface2,
    onSurfaceVariant = WiskeyTextSecondary,
    outline = WiskeyBorderSubtle,
    outlineVariant = WiskeyBorderStrong
)

@Composable
fun ComposeEmptyActivityTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = WiskeyDarkColorScheme,
        typography = Typography,
        content = content
    )
}
