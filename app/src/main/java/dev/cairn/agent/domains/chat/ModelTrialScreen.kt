package dev.cairn.agent.domains.chat

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.shared.llm.ModelFile
import java.util.Locale

/** Essaie le LLM à côté des règles. Rien de ce qui est lu ici n'est enregistré. */
@Composable
internal fun ModelTrialScreen(trial: ModelTrial, second: SecondReading, misread: List<String>, onShare: (String) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val state by trial.state.collectAsState()
    LaunchedEffect(trial) { trial.refresh() }
    DisposableEffect(trial) { onDispose { trial.leave() } }

    val busy = state.running != null || state.importing
    val view = LocalView.current
    DisposableEffect(busy) {
        view.keepScreenOn = busy
        onDispose { view.keepScreenOn = false }
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onBack) { Text("Retour") }
        Text("Modèle local", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Gemma 4 E2B relit sur le téléphone, sans Internet, les phrases dont le chat ne tire qu'une note.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        state.problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        val bytes = state.modelBytes
        when {
            state.importing -> {
                Text("Copie du modèle dans Cairn")
                val progress = state.progress
                if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator({ progress }, Modifier.fillMaxWidth())
                TextButton(trial::stop) { Text("Annuler") }
            }
            bytes == null -> GetModel(trial)
            else -> {
                val enabled by second.enabled.collectAsState()
                Row(
                    Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = second::enable),
                    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                ) {
                    Text("Aider le chat", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Switch(enabled, onCheckedChange = null)
                }
                Text("Essayer", style = MaterialTheme.typography.titleMedium)
                Text("Compare le modèle aux règles. Rien n'est enregistré dans tes apps.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Compare(trial, state, bytes, misread, busy, onShare)
            }
        }
    }
}

@Composable
private fun GetModel(trial: ModelTrial) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(trial::import) }
    Text("1. Télécharge le modèle avec ton navigateur, de préférence en Wi-Fi : il pèse 2,6 Go.")
    Button({ context.open(Intent(Intent.ACTION_VIEW, Uri.parse(ModelFile.DOWNLOAD_URL))) }) { Text("Télécharger") }
    Text("2. Choisis le fichier téléchargé. Cairn en garde une copie : tu pourras ensuite supprimer l'original.")
    Button({ picker.launch(arrayOf("*/*")) }) { Text("Choisir le fichier") }
}

@Composable
private fun Compare(
    trial: ModelTrial, state: TrialState, bytes: Long, misread: List<String>, busy: Boolean, onShare: (String) -> Unit,
) {
    var phrase by rememberSaveable { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(!state.gpu, { trial.useGpu(false) }, { Text("Processeur") }, enabled = !busy)
        FilterChip(state.gpu, { trial.useGpu(true) }, { Text("Puce graphique") }, enabled = !busy)
    }
    OutlinedTextField(phrase, { phrase = it }, Modifier.fillMaxWidth(), label = { Text("Une phrase, comme dans le chat") })
    Button({ trial.compare(listOf(phrase)) }, enabled = !busy && phrase.isNotBlank()) { Text("Comparer") }
    OutlinedButton({ trial.compare(TRIAL_PHRASES) }, enabled = !busy) { Text("Essayer ${TRIAL_PHRASES.size} phrases d'exemple") }
    if (misread.isNotEmpty()) {
        OutlinedButton({ trial.compare(misread) }, enabled = !busy) { Text("Essayer mes phrases mal comprises (${misread.size})") }
    }
    state.running?.let {
        Text(it)
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(trial::stop) { Text("Arrêter") }
    }
    state.loadSeconds?.let { Text("Modèle chargé en ${secondsLabel(it)}", color = MaterialTheme.colorScheme.onSurfaceVariant) }

    state.results.forEach { result ->
        Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                Text("« ${result.phrase} »", style = MaterialTheme.typography.titleMedium)
                Text("Règles", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(result.rules)
                Text("Modèle, ${secondsLabel(result.seconds)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(result.model)
            }
        }
    }
    if (state.results.isNotEmpty()) OutlinedButton({ onShare(trialText(state)) }) { Text("Partager les résultats") }
    TextButton(trial::deleteModel, enabled = !busy) {
        Text("Supprimer le modèle (${String.format(Locale.FRENCH, "%.1f", bytes / 1e9)} Go)")
    }
}
