package dev.cairn.agent.domains.agenda

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.PendingActionEntity
import dev.cairn.agent.shared.db.PendingActionStatus
import dev.cairn.agent.shared.db.PendingActionType
import org.json.JSONObject

/**
 * Carte affichant les actions en attente de validation (pending_actions).
 * Boutons Valider / Ignorer en 1 tap.
 */
@Composable
fun PendingActionsCard(
    database: CairnDatabase,
    onValidateCalendar: (PendingActionEntity, CalendarEventDraft) -> Unit,
    onIgnore: (PendingActionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pendingActions by database.pendingActionDao()
        .observeByStatus(PendingActionStatus.PENDING)
        .collectAsState(initial = emptyList())

    val calendarActions = pendingActions.filter { it.type == PendingActionType.CALENDAR_EVENT }
    if (calendarActions.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Actions en attente", style = MaterialTheme.typography.titleMedium)
        calendarActions.forEach { action ->
            PendingActionItem(
                action = action,
                onValidate = { onValidateCalendar(action, parsePayload(action.payloadJson)) },
                onIgnore = { onIgnore(action) },
            )
        }
    }
}

@Composable
private fun PendingActionItem(
    action: PendingActionEntity,
    onValidate: () -> Unit,
    onIgnore: () -> Unit,
) {
    val payload = parsePayload(action.payloadJson)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(payload.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                " ${payload.startIso} · ${payload.durationMin} min",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            payload.location?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onValidate) { Text("Valider") }
                OutlinedButton(onClick = onIgnore) { Text("Ignorer") }
            }
        }
    }
}

private fun parsePayload(json: String): CalendarEventDraft {
    val obj = JSONObject(json)
    return CalendarEventDraft(
        title = obj.getString("title"),
        startIso = obj.getString("startIso"),
        durationMin = obj.getLong("durationMin"),
        location = obj.optString("location").takeIf { it.isNotEmpty() && it != "null" },
    )
}
