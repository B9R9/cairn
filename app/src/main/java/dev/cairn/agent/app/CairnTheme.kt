package dev.cairn.agent.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Gris de pierre et un seul accent ocre, réservé à ce qui se touche ou demande une action. */
private val CairnColors = darkColorScheme(
    primary = Color(0xFFE8B067),
    onPrimary = Color(0xFF3A2500),
    primaryContainer = Color(0xFF4A3414),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = Color(0xFFC9C4BA),
    onSecondary = Color(0xFF2F2C26),
    secondaryContainer = Color(0xFF45413A),
    onSecondaryContainer = Color(0xFFE6E1D7),
    background = Color(0xFF141311),
    onBackground = Color(0xFFE8E4DC),
    surface = Color(0xFF141311),
    onSurface = Color(0xFFE8E4DC),
    surfaceVariant = Color(0xFF35322C),
    onSurfaceVariant = Color(0xFFB8B2A6),
    surfaceContainerLowest = Color(0xFF0F0E0C),
    surfaceContainerLow = Color(0xFF1B1A17),
    surfaceContainer = Color(0xFF201E1B),
    surfaceContainerHigh = Color(0xFF2A2824),
    surfaceContainerHighest = Color(0xFF35322D),
    outline = Color(0xFF8D877B),
    outlineVariant = Color(0xFF45413A),
)

@Composable
internal fun CairnTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = CairnColors, content = content)
