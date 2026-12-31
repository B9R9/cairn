package dev.cairn.agent.domains.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.EntryForm
import java.io.File
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Une phrase que Cairn a mal comprise. [id] : moment du signalement, en millisecondes. */
internal data class Misreading(val id: Long, val phrase: String, val understood: String)

/** Les phrases signalées, gardées sur le téléphone. Effacer la conversation ne les efface pas. */
internal class Misreadings(file: File) {
    private val file = JsonListFile<Misreading>(
        file, { JSONObject().put("id", it.id).put("phrase", it.phrase).put("understood", it.understood) },
        { Misreading(it.getLong("id"), it.getString("phrase"), it.getString("understood")) },
    )
    private val _all = MutableStateFlow(this.file.load())
    val all: StateFlow<List<Misreading>> = _all.asStateFlow()

    /** Renvoie l'identifiant du signalement, ou null si rien n'a pu être enregistré. */
    fun add(phrase: String, understood: String): Long? {
        val id = maxOf(System.currentTimeMillis(), (_all.value.lastOrNull()?.id ?: 0) + 1)
        return id.takeIf { change(_all.value + Misreading(id, phrase, understood)) }
    }

    fun remove(id: Long) = change(_all.value.filter { it.id != id })

    private fun change(next: List<Misreading>): Boolean = file.save(next).also { if (it) _all.value = next }
}

private val DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy")

/** Ce que Cairn avait compris, pour le comparer à la phrase. */
internal fun understoodText(reply: ChatMessage): String =
    if (reply.proposals.isEmpty()) reply.text
    else reply.proposals.joinToString("\n") { "${it.form.kind.label} : ${formLine(it.form)}" }

internal fun formLine(form: EntryForm) =
    listOfNotNull(form.text.replace('\n', ' '), form.date?.format(DAY), form.time?.toString(), form.repeat?.label()).joinToString(", ")

internal fun shareText(all: List<Misreading>) = "Phrases que Cairn a mal comprises :\n\n" +
    all.joinToString("\n\n") { "« ${it.phrase} »\nCompris :\n${it.understood}" }

@Composable
internal fun MisreadScreen(all: List<Misreading>, onShare: () -> Unit, onRemove: (Long) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            TextButton(onBack) { Text("Retour") }
            Text("Phrases mal comprises", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (all.isEmpty()) "Aucune pour l'instant. Dans le chat, touche « Mal compris » sous une réponse de Cairn."
                else "Elles restent sur ton téléphone tant que tu ne les partages pas.",
                Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (all.isNotEmpty()) Button(onShare) { Text("Tout partager") }
        }
        items(all.asReversed(), key = { it.id }) { misreading ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("« ${misreading.phrase} »", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Compris : ${misreading.understood}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton({ onRemove(misreading.id) }) { Icon(Icons.Filled.Delete, "Supprimer « ${misreading.phrase} »") }
            }
        }
    }
}
