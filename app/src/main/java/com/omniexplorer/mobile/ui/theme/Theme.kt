package com.omniexplorer.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val OmniDarkColorScheme = darkColorScheme(
    primary = Indigo500,
    onPrimary = Slate100,
    primaryContainer = Indigo600,
    onPrimaryContainer = Slate100,
    secondary = Emerald500,
    onSecondary = Slate950,
    secondaryContainer = Emerald950,
    onSecondaryContainer = Emerald400,
    background = Slate950,
    onBackground = Slate100,
    surface = Slate900,
    onSurface = Slate100,
    surfaceVariant = Slate800,
    onSurfaceVariant = Slate300,
    outline = Slate700,
    error = Rose400
)

@Composable
fun OmniExplorerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OmniDarkColorScheme,
        content = content
    )
}
