package dev.cairn.agent.domains.brainstorm

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.ItemRepository
import kotlinx.coroutines.launch

/** Séance de brainstorming : écoute, puis choix des items à créer. Quitter l'écran ne coupe pas l'écoute. */
@Composable
fun BrainstormScreen(session: BrainstormSession, items: ItemRepository, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by session.state.collectAsState()
    var micRefused by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
        // La notification est facultative ; seul le micro est indispensable.
        micRefused = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        if (!micRefused) BrainstormService.start(ctx)
    }

    BackHandler(onBack = onClose)
    BrainstormContent(
        state = state,
        notice = if (micRefused) "Autorisation du micro refusée." else downloadMessage,
        onStart = {
            downloadMessage = null
            val wanted = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            }.filter { ctx.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (Manifest.permission.RECORD_AUDIO in wanted) permissions.launch(wanted.toTypedArray())
            else {
                micRefused = false
                BrainstormService.start(ctx)
            }
        },
        onStop = { BrainstormService.stop(ctx) },
        onOpenAppSettings = if (!micRefused) null else {
            {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                )
            }
        },
        onDownloadModel = {
            downloadMessage =
                if (ContinuousListener.downloadModel(ctx)) "Téléchargement du français demandé à Android. Réessaie dans quelques minutes."
                else "Installe le français dans les réglages de reconnaissance vocale d'Android."
        },
        onSelect = session::setSelected,
        onEdit = session::edit,
        onPromote = session::promote,
        onKeepTranscript = session::setKeepTranscript,
        onSave = { scope.launch { session.save(items) } },
        onDiscard = session::discard,
        onClose = onClose,
    )
}

@Composable
internal fun BrainstormContent(
    state: BrainstormState,
    notice: String?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenAppSettings: (() -> Unit)?,
    onDownloadModel: () -> Unit,
    onSelect: (Long, Boolean) -> Unit,
    onEdit: (Long, Idea) -> Unit,
    onPromote: (String) -> Unit,
    onKeepTranscript: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
    onClose: () -> Unit,
) {
    var editing by remember { mutableStateOf<ProposedIdea?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val stopped = state.phase == BrainstormPhase.STOPPED

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brainstorming", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClose) { Text("Fermer") }
            }
        }
        item { if (state.isActive) ListeningCard(state, onStop) else StartCard(state, onStart) }
        (notice ?: state.message)?.let { message ->
            item { Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        }
        onOpenAppSettings?.let { open -> item { OutlinedButton(open) { Text("Ouvrir les autorisations") } } }
        if (state.modelMissing && stopped) {
            item { OutlinedButton(onDownloadModel) { Text("Installer le français") } }
        }

        if (state.ideas.isNotEmpty()) {
            item { Text("Items proposés (${state.ideas.size})", style = MaterialTheme.typography.titleMedium) }
            items(state.ideas, key = { "idea-${it.id}" }) { proposed ->
                IdeaRow(proposed, enabled = state.phase != BrainstormPhase.SAVING, onSelect) { editing = proposed }
            }
        } else if (state.hasContent) {
            item { Text("Aucune idée repérée pour l'instant.") }
        }

        if (state.others.isNotEmpty()) {
            item {
                Column {
                    Text("Autres phrases", style = MaterialTheme.typography.titleMedium)
                    Text("Elles ne seront pas gardées, sauf si tu en fais une note.", style = MaterialTheme.typography.bodySmall)
                }
            }
            items(state.others) { sentence ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sentence, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton({ onPromote(sentence) }, enabled = state.phase != BrainstormPhase.SAVING) { Text("En faire une note") }
                }
            }
        }

        if (stopped && state.hasContent) {
            item {
                SaveSection(state, onKeepTranscript, onSave) { confirmDiscard = true }
            }
        }
    }

    editing?.let { proposed ->
        EditIdeaDialog(proposed.idea, onDismiss = { editing = null }) {
            onEdit(proposed.id, it)
            editing = null
        }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Abandonner la séance ?") },
            text = { Text("Les items proposés et la transcription seront effacés.") },
            confirmButton = { TextButton({ confirmDiscard = false; onDiscard() }) { Text("Abandonner") } },
            dismissButton = { TextButton({ confirmDiscard = false }) { Text("Garder") } },
        )
    }
}

@Composable
private fun StartCard(state: BrainstormState, onStart: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Parle librement : Cairn repère les idées et les actions, puis tu choisis lesquelles garder.")
            Text(
                "Préviens les personnes présentes, leurs paroles sont aussi transcrites. " +
                    "Tout reste sur le téléphone et le son n'est pas enregistré.",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onStart, enabled = state.phase == BrainstormPhase.STOPPED) {
                Text(if (state.hasContent) "Reprendre l'écoute" else "Commencer l'écoute")
            }
        }
    }
}

@Composable
private fun ListeningCard(state: BrainstormState, onStop: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (state.phase == BrainstormPhase.STARTING) "Préparation du micro…" else "● Micro ouvert",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(state.partial.ifEmpty { "L'écoute continue écran éteint, jusqu'à ce que tu l'arrêtes." })
            Button(onStop) { Text("Arrêter l'écoute") }
        }
    }
}

@Composable
private fun SaveSection(
    state: BrainstormState,
    onKeepTranscript: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDiscard: () -> Unit,
) {
    val selected = state.ideas.count { it.selected }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Garder la transcription")
                Text("Dans une note reliée aux items", style = MaterialTheme.typography.bodySmall)
            }
            Switch(state.keepTranscript, onKeepTranscript)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onSave, enabled = selected > 0 || state.keepTranscript) {
                Text(if (selected > 0) "Ajouter ($selected)" else "Ajouter")
            }
            OutlinedButton(onDiscard) { Text("Abandonner") }
        }
    }
}
