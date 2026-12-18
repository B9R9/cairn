package dev.cairn.agent.domains.capture

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.VaultFtsEntity
import dev.cairn.agent.shared.vault.VaultGateway
import dev.cairn.agent.shared.vault.VaultNotConfigured
import dev.cairn.agent.shared.vault.VaultPermissionLost
import kotlinx.coroutines.CancellationException

/** Texte brut d'une note, sans son frontmatter YAML. Un `---` dans le corps est conservé. */
internal fun stripFrontmatter(content: String): String {
    val match = FRONTMATTER.find(content) ?: return content
    return content.substring(match.value.length).trimStart('\r', '\n')
}

private val FRONTMATTER = Regex("\\A---\\r?\\n(.*?)\\r?\\n---[ \\t]*(\\r?\\n|\\z)", RegexOption.DOT_MATCHES_ALL)

/** Lecture seule d'une note du vault, avec retour à la liste et ouverture dans Obsidian. */
@Composable
fun ReadNoteScreen(
    note: VaultFtsEntity,
    vault: VaultGateway,
    onBack: () -> Unit,
    openInObsidian: (String) -> Unit,
) {
    var content by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val path = listOf(note.folder, "${note.title}.md").filter { it.isNotEmpty() }.joinToString("/")

    LaunchedEffect(note.docUri) {
        try {
            content = stripFrontmatter(vault.read(note.docUri, Int.MAX_VALUE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: VaultNotConfigured) {
            error = "Aucun vault choisi : va dans Réglages → Diagnostic système."
        } catch (e: VaultPermissionLost) {
            error = "Accès au vault perdu : choisis-le à nouveau dans Réglages."
        } catch (e: Exception) {
            error = "Note illisible (supprimée ?) : ${e.message ?: e.javaClass.simpleName}"
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onBack) { Text("← Retour") }
        Text(note.title, style = MaterialTheme.typography.headlineSmall)
        Text(path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
            content == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            else -> LazyColumn(Modifier.weight(1f)) {
                item { Text(content!!, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        OutlinedButton({ openInObsidian(path) }, Modifier.fillMaxWidth()) { Text("Ouvrir dans Obsidian") }
    }
}
