package dev.cairn.agent.domains.brainstorm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.ui.LivingCairn
import dev.cairn.agent.shared.ui.PresenceState

/** Écoute en cours : même présence que la prise de note à la voix. Fermer ne coupe pas le micro. */
@Composable
internal fun ListeningContent(state: BrainstormState, level: Float, onStop: () -> Unit, onClose: () -> Unit) {
    val presence = when {
        state.phase == BrainstormPhase.STARTING -> PresenceState.PREPARING
        state.partial.isNotEmpty() -> PresenceState.SPEAKING
        else -> PresenceState.LISTENING
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth()) {
                IconButton(onClose) { Icon(Icons.Filled.Close, "Fermer sans arrêter l'écoute") }
            }
            LivingCairn(presence, level, Modifier.weight(1.4f).widthIn(max = 420.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true),
                Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
            ) {
                Text(
                    if (presence == PresenceState.PREPARING) "Un instant…" else "Micro ouvert, même écran éteint",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(state.partial, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
            state.ideas.lastOrNull()?.let { last ->
                Text(
                    "${ideaCount(state.ideas.size)} · ${last.idea.title}",
                    Modifier.padding(top = 12.dp), maxLines = 2, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Button(onStop, Modifier.padding(top = 16.dp)) { Text("Arrêter l'écoute") }
        }
    }
}

private fun ideaCount(count: Int) = if (count > 1) "$count items repérés" else "1 item repéré"
