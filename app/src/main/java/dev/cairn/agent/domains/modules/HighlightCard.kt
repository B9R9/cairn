package dev.cairn.agent.domains.modules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.longDayLabel
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.PEBBLE_COLORS

/** Une déduction de l'app, avec ce qu'on peut en faire. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HighlightCard(highlight: Highlight, does: (Does) -> Unit) {
    var revealed by rememberSaveable(highlight.title) { mutableStateOf(false) }
    val pebbles = LocalLook.current == Look.PEBBLES
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), MaterialTheme.shapes.large,
        if (pebbles) PEBBLE_COLORS[2].copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(4.dp)) {
            Text(highlight.title, style = MaterialTheme.typography.titleMedium)
            highlight.drink?.let { DrinkArt(it, 104.dp, Modifier.align(Alignment.CenterHorizontally)) }
            highlight.lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (highlight.chart.size > 1) Curve(highlight.chart)
            if (revealed) highlight.hidden?.let { Text(it, style = MaterialTheme.typography.headlineSmall) }
            val shown = highlight.actions.filter { revealed || !it.afterReveal }
            val hides = highlight.hidden != null && !revealed
            if (shown.isNotEmpty() || hides) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hides) Button({ revealed = true }) { Text("Voir la réponse") }
                shown.forEach { action -> OutlinedButton({ revealed = false; does(action.does) }) { Text(action.label) } }
            }
        }
    }
}

/** Du plus ancien au plus récent. Les valeurs utiles sont écrites au-dessus. */
@Composable
private fun Curve(values: List<Double>) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(64.dp).padding(vertical = 8.dp).clearAndSetSemantics {}) {
        val low = values.min()
        val room = (values.max() - low).takeIf { it > 0 } ?: 1.0
        val points = values.mapIndexed { i, value -> Offset(size.width * i / (values.size - 1), (size.height * (1 - (value - low) / room)).toFloat()) }
        val line = Path().apply { moveTo(points[0].x, points[0].y); points.drop(1).forEach { lineTo(it.x, it.y) } }
        drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, 4.dp.toPx(), points.last())
    }
}

/** De très gros boutons, pour le téléphone d'un proche : appeler, et voir la journée. */
@Composable
internal fun SimpleScreen(view: ModuleView, onClose: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onClose)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(18.dp)) {
        Text(longDayLabel(view.today), style = MaterialTheme.typography.displaySmall)
        val today = view.cards.filter { !it.done && moduleOf(it) == EldersModule && it.due != null && it.due <= view.today }
        if (today.isNotEmpty()) Text(today.joinToString("\n") { "${it["heure"]} ${it.title}".trim() }, style = MaterialTheme.typography.headlineMedium)
        val people = elders(view.cards)
        people.forEach { person ->
            Button({ context.open(callLink(person.title, person["phone"])) }, Modifier.fillMaxWidth().heightIn(min = 110.dp), shape = MaterialTheme.shapes.extraLarge) {
                Text("Appeler ${person.title}", style = MaterialTheme.typography.headlineLarge)
            }
        }
        if (people.isEmpty()) Text("Ajoute un proche avec son numéro de téléphone pour voir son bouton ici.", style = MaterialTheme.typography.headlineSmall)
        TextButton(onClose) { Text("Quitter l'écran simple") }
    }
}
