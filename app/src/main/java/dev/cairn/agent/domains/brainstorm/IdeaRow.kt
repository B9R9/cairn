package dev.cairn.agent.domains.brainstorm

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.items.whenLabel
import dev.cairn.agent.domains.kitchen.KitchenTarget
import java.time.LocalDate
import java.time.ZoneId

/** Un tap sur la ligne ouvre la modification ; la case décide si l'item sera créé. */
@Composable
internal fun IdeaRow(proposed: ProposedIdea, enabled: Boolean, onSelect: (Long, Boolean) -> Unit, onOpen: () -> Unit) {
    val idea = proposed.idea
    val summary = listOfNotNull(
        idea.kitchen?.let { "Coursy, ${it.label.lowercase()}" } ?: if (idea.kind == ItemKind.ACTION) "Action" else "Note",
        idea.dueAt?.let { dueLabel(it, idea.dueHasTime) },
        "Important".takeIf { idea.important },
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClickLabel = "Modifier", onClick = onOpen).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            proposed.selected, { onSelect(proposed.id, it) },
            Modifier.semantics { contentDescription = "Garder : ${idea.title}" },
            enabled = enabled,
        )
        Column {
            Text(idea.title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Plein écran, comme l'éditeur des autres entrées : le clavier laisse la place aux champs. */
@Composable
internal fun EditIdeaScreen(idea: Idea, onDismiss: () -> Unit, onConfirm: (Idea) -> Unit) {
    var draft by remember { mutableStateOf(idea) }
    BackHandler(onBack = onDismiss)
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Modifier l'item", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                draft.title, { draft = draft.copy(title = it) }, Modifier.fillMaxWidth(), label = { Text("Description courte") },
            )
            OutlinedTextField(
                draft.details, { draft = draft.copy(details = it) }, Modifier.fillMaxWidth(), label = { Text("Détails") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(draft.kitchen == null && draft.kind == ItemKind.ACTION, { draft = draft.copy(kind = ItemKind.ACTION, kitchen = null) }, { Text("Action") })
                FilterChip(draft.kitchen == null && draft.kind == ItemKind.NOTE, { draft = draft.copy(kind = ItemKind.NOTE, kitchen = null) }, { Text("Note") })
                FilterChip(draft.important, { draft = draft.copy(important = !draft.important) }, { Text("Important") })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KitchenTarget.entries.forEach { target ->
                    FilterChip(draft.kitchen == target, { draft = draft.copy(kitchen = target) }, { Text(target.label) })
                }
            }
            draft.dueAt?.let { due ->
                OutlinedButton({ draft = draft.copy(dueAt = null, dueHasTime = false) }) {
                    Text("Retirer la date : ${dueLabel(due, draft.dueHasTime)}")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ onConfirm(draft.copy(title = draft.title.trim())) }, enabled = draft.title.isNotBlank()) { Text("Valider") }
                OutlinedButton(onDismiss) { Text("Annuler") }
            }
        }
    }
}

private fun dueLabel(millis: Long, hasTime: Boolean): String =
    ZoneId.systemDefault().let { zone -> whenLabel(millis, hasTime, LocalDate.now(zone), zone) }
