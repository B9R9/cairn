package dev.cairn.agent.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Bleu nuit et bleu-vert calme, l'accent réservé à ce qui se touche ou demande une action.
 * L'ambre (tertiary) ne sert qu'au cœur de la présence, quand Cairn écoute.
 */
private val CairnColors = darkColorScheme(
    primary = Color(0xFF7CC9D0),
    onPrimary = Color(0xFF00363C),
    primaryContainer = Color(0xFF134A52),
    onPrimaryContainer = Color(0xFFB8ECF1),
    secondary = Color(0xFF82A9EA),
    onSecondary = Color(0xFF0F2E5C),
    secondaryContainer = Color(0xFF2A4258),
    onSecondaryContainer = Color(0xFFD7E5F0),
    tertiary = Color(0xFFF0C08A),
    onTertiary = Color(0xFF452B08),
    tertiaryContainer = Color(0xFF5B411F),
    onTertiaryContainer = Color(0xFFFFDDB8),
    background = Color(0xFF0C1A28),
    onBackground = Color(0xFFE4ECF2),
    surface = Color(0xFF0C1A28),
    onSurface = Color(0xFFE4ECF2),
    surfaceVariant = Color(0xFF28405A),
    onSurfaceVariant = Color(0xFFA9BBCA),
    surfaceContainerLowest = Color(0xFF08131E),
    surfaceContainerLow = Color(0xFF112131),
    surfaceContainer = Color(0xFF16283A),
    surfaceContainerHigh = Color(0xFF1F3347),
    surfaceContainerHighest = Color(0xFF293E53),
    outline = Color(0xFF7A91A5),
    outlineVariant = Color(0xFF34495D),
)

@Composable
internal fun CairnTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = CairnColors, content = content)
