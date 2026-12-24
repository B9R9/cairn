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
    secondary = Color(0xFF86A8DB),
    onSecondary = Color(0xFF12305A),
    secondaryContainer = Color(0xFF2E424B),
    onSecondaryContainer = Color(0xFFD7E5EA),
    tertiary = Color(0xFFF0C08A),
    onTertiary = Color(0xFF452B08),
    tertiaryContainer = Color(0xFF5B411F),
    onTertiaryContainer = Color(0xFFFFDDB8),
    background = Color(0xFF0E171C),
    onBackground = Color(0xFFE3EBED),
    surface = Color(0xFF0E171C),
    onSurface = Color(0xFFE3EBED),
    surfaceVariant = Color(0xFF26353D),
    onSurfaceVariant = Color(0xFFA9B9BF),
    surfaceContainerLowest = Color(0xFF0A1216),
    surfaceContainerLow = Color(0xFF131E24),
    surfaceContainer = Color(0xFF18242B),
    surfaceContainerHigh = Color(0xFF213038),
    surfaceContainerHighest = Color(0xFF2B3B44),
    outline = Color(0xFF7C8F97),
    outlineVariant = Color(0xFF36474F),
)

@Composable
internal fun CairnTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = CairnColors, content = content)
