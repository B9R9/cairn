package dev.cairn.agent.domains.brainstorm

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.ItemKind
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Un tap sur la ligne ouvre la modification ; la case décide si l'item sera créé. */
@Composable
internal fun IdeaRow(proposed: ProposedIdea, enabled: Boolean, onSelect: (Long, Boolean) -> Unit, onOpen: () -> Unit) {
    val idea = proposed.idea
    val summary = listOfNotNull(
        if (idea.kind == ItemKind.ACTION) "Action" else "Note",
        idea.dueAt?.let { dueLabel(it, idea.dueHasTime) },
        "Important".takeIf { idea.important },
    ).joinToString(" · ")
    ListItem(
        headlineContent = { Text(idea.title) },
        supportingContent = { Text(summary) },
        leadingContent = {
            Checkbox(
                proposed.selected, { onSelect(proposed.id, it) },
                Modifier.semantics { contentDescription = "Garder : ${idea.title}" },
                enabled = enabled,
            )
        },
        modifier = Modifier.clickable(enabled = enabled, onClickLabel = "Modifier", onClick = onOpen),
    )
}

@Composable
internal fun EditIdeaDialog(idea: Idea, onDismiss: () -> Unit, onConfirm: (Idea) -> Unit) {
    var draft by remember { mutableStateOf(idea) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifier l'item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    draft.title, { draft = draft.copy(title = it) }, Modifier.fillMaxWidth(), label = { Text("Description courte") },
                )
                OutlinedTextField(
                    draft.details, { draft = draft.copy(details = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Détails") }, maxLines = 5,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(draft.kind == ItemKind.ACTION, { draft = draft.copy(kind = ItemKind.ACTION) }, { Text("Action") })
                    FilterChip(draft.kind == ItemKind.NOTE, { draft = draft.copy(kind = ItemKind.NOTE) }, { Text("Note") })
                    FilterChip(draft.important, { draft = draft.copy(important = !draft.important) }, { Text("Important") })
                }
                draft.dueAt?.let { due ->
                    TextButton({ draft = draft.copy(dueAt = null, dueHasTime = false) }) {
                        Text("Retirer la date : ${dueLabel(due, draft.dueHasTime)}")
                    }
                }
            }
        },
        confirmButton = {
            TextButton({ onConfirm(draft.copy(title = draft.title.trim())) }, enabled = draft.title.isNotBlank()) { Text("Valider") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Annuler") } },
    )
}

private fun dueLabel(millis: Long, hasTime: Boolean): String =
    (if (hasTime) DAY_TIME else DAY).format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)
private val DAY_TIME = DateTimeFormatter.ofPattern("EEE d MMM 'à' HH'h'mm", Locale.FRENCH)
