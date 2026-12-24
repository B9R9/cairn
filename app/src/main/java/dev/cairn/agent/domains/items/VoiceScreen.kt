package dev.cairn.agent.domains.items

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.capture.SpeechCaptureController
import dev.cairn.agent.shared.ui.LivingCairn
import dev.cairn.agent.shared.ui.PresenceState

/** Prise de note à la voix, plein écran. Nécessite l'autorisation du micro. */
@Composable
internal fun VoiceScreen(onText: (String) -> Unit, onWrite: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(PresenceState.PREPARING) }
    var level by remember { mutableFloatStateOf(0f) }
    var heard by remember { mutableStateOf("") }
    /** Texte des écoutes précédentes : reprendre après une coupure le complète. */
    var before by remember { mutableStateOf("") }
    fun withBefore(text: String) = listOf(before, text).filter { it.isNotBlank() }.joinToString(" ")
    var error by remember { mutableStateOf<String?>(null) }
    val deliver by rememberUpdatedState(onText)

    val speech = remember {
        SpeechCaptureController(
            context,
            onPartial = { heard = withBefore(it) },
            onFinal = { deliver(withBefore(it)) },
            onStopped = { problem ->
                state = PresenceState.STOPPED
                error = problem
            },
            onPresence = { state = it },
            onLevel = { level = it },
        )
    }
    fun listen() {
        state = PresenceState.PREPARING
        error = null
        before = heard
        speech.start()
    }
    LaunchedEffect(speech) { listen() }
    DisposableEffect(speech) { onDispose { speech.release() } }

    /** Ce qui a déjà été entendu n'est jamais perdu. */
    fun leave(otherwise: () -> Unit) = if (heard.isNotBlank()) onText(heard) else otherwise()
    BackHandler { leave(onClose) }

    VoiceContent(
        state, level, heard, error,
        onFinish = { if (heard.isBlank()) speech.stop() else onText(heard) },
        onRetry = ::listen,
        onWrite = { leave(onWrite) },
        onClose = { leave(onClose) },
    )
}

@Composable
internal fun VoiceContent(
    state: PresenceState,
    level: Float,
    heard: String,
    error: String?,
    onFinish: () -> Unit,
    onRetry: () -> Unit,
    onWrite: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.safeDrawingPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth()) {
                IconButton(onClose) { Icon(Icons.Filled.Close, "Fermer") }
            }
            LivingCairn(state, level, Modifier.weight(1.4f).widthIn(max = 420.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true),
                Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
            ) {
                Text(
                    error ?: when (state) {
                        PresenceState.PREPARING -> "Un instant…"
                        PresenceState.LISTENING, PresenceState.SPEAKING -> "Je t'écoute"
                        PresenceState.STOPPED -> "Micro coupé"
                    },
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(heard, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            }
            Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onWrite) { Text("Écrire") }
                if (state == PresenceState.STOPPED && heard.isBlank()) Button(onRetry) { Text("Réessayer") }
                else Button(onFinish) { Text("Terminer") }
            }
        }
    }
}
