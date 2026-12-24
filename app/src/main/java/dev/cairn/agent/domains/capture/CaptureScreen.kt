package dev.cairn.agent.domains.capture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.VaultFtsDao
import dev.cairn.agent.shared.db.VaultFtsEntity
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.UserInput
import dev.cairn.agent.shared.orchestrator.WaterfallOrchestrator
import dev.cairn.agent.shared.vault.VaultGateway
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CaptureScreen(
    capture: CaptureQuickNote,
    index: IndexVaultNotes,
    search: VaultFtsDao,
    vault: VaultGateway,
    vaultName: () -> String?,
    refresh: Int,
    orchestrator: WaterfallOrchestrator? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var savedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var listening by remember { mutableStateOf(false) }
    var indexVersion by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf(emptyList<VaultFtsEntity>()) }
    var cairnNotes by remember { mutableStateOf(emptyList<VaultFtsEntity>()) }
    var selectedNote by rememberSaveable { mutableStateOf<VaultFtsEntity?>(null) }

    fun openInObsidian(path: String) {
        val uri = "obsidian://open?vault=${Uri.encode(vaultName().orEmpty())}&file=${Uri.encode(path)}"
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }
            .onFailure { Toast.makeText(ctx, "Obsidian introuvable", Toast.LENGTH_LONG).show() }
    }

    /** Le brouillon n'est vidé que si c'est bien lui qui vient d'être écrit. */
    fun save(text: String, source: CaptureSource) = scope.launch {
        when (val result = capture.capture(text, source)) {
            is CaptureResult.Saved -> {
                if (draft == text) draft = ""
                savedPath = result.path
                status = "Enregistré : ${result.path}"
                indexVersion++
                // Analyser le texte capturé pour détecter une action (agenda, départ…)
                orchestrator?.takeUnless { isNoteCommand(text) }?.let { orch ->
                    val actionResult = orch.execute(UserInput(text))
                    when (actionResult) {
                        is CairnResult.PendingAction ->
                            status = "Note enregistrée. Action détectée : ${actionResult.message}"
                        is CairnResult.Success ->
                            status = "Note enregistrée. ${actionResult.message}"
                        else -> Unit // Erreur ou LLM fallback : on garde le message de capture
                    }
                }
            }
            is CaptureResult.Failure -> {
                savedPath = null
                status = result.message
            }
        }
    }

    val speech = remember {
        SpeechCaptureController(
            ctx,
            onPartial = { draft = it },
            onFinal = { draft = it; save(it, CaptureSource.VOICE) },
            onStopped = { error -> listening = false; if (error != null) status = error },
        )
    }
    DisposableEffect(speech) { onDispose { speech.release() } }

    fun dictate() {
        listening = true
        status = "J'écoute…"
        speech.start()
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dictate() else status = "Autorisation du micro refusée."
    }

    LaunchedEffect(refresh) {
        try {
            index.sync()
            indexVersion++
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = e.message
        }
    }
    LaunchedEffect(query, indexVersion) {
        results = if (query.isBlank()) emptyList() else search.search(query)
        cairnNotes = search.cairnNotes()
    }

    if (selectedNote != null) {
        ReadNoteScreen(
            note = selectedNote!!,
            vault = vault,
            onBack = { selectedNote = null },
            openInObsidian = { path -> openInObsidian(path) },
        )
        return
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Capture", style = MaterialTheme.typography.headlineSmall) }
        item {
            OutlinedTextField(
                draft, { draft = it }, Modifier.fillMaxWidth(), label = { Text("Nouvelle note") }, minLines = 3,
            )
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ save(draft, CaptureSource.TEXT) }, enabled = draft.isNotBlank() && !listening) {
                    Text("Enregistrer")
                }
                OutlinedButton({
                    if (listening) speech.stop()
                    else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) dictate()
                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }) { Text(if (listening) "Terminer" else "Micro") }
                OutlinedButton({
                    val clip = clipboardText(ctx)
                    if (clip == null) status = "Le presse-papiers ne contient pas de texte."
                    else save(clip, CaptureSource.CLIPBOARD)
                }) { Text("Capturer le presse-papiers") }
            }
        }
        status?.let { message -> item { Text(message) } }
        savedPath?.let { path -> item { OutlinedButton({ openInObsidian(path) }) { Text("Ouvrir dans Obsidian") } } }
        item {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Chercher dans le vault") }, singleLine = true,
            )
        }
        if (query.isBlank()) {
            item { Text("Mes notes", style = MaterialTheme.typography.titleMedium) }
            items(cairnNotes, key = { it.docUri }) { note ->
                NoteListItem(note) { selectedNote = note }
            }
        } else {
            items(results, key = { it.docUri }) { note ->
                NoteListItem(note) { selectedNote = note }
            }
        }
    }
}

@Composable
private fun NoteListItem(note: VaultFtsEntity, onClick: () -> Unit) {
    val path = listOf(note.folder, "${note.title}.md").filter { it.isNotEmpty() }.joinToString("/")
    ListItem(
        headlineContent = { Text(note.title) },
        supportingContent = { Text(note.body.take(200), maxLines = 2, overflow = TextOverflow.Ellipsis) },
        overlineContent = { Text(note.folder) },
        modifier = Modifier.clickable { onClick() },
    )
}
