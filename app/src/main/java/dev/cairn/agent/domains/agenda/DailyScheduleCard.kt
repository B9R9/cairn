package dev.cairn.agent.domains.agenda

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.departure.DepartureChecklists
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.PendingActionStatus
import dev.cairn.agent.shared.db.PendingActionType
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

/**
 * Agenda du jour : liste tous les événements et départs du jour avec
 * lien, rappels prévus et contenu (checklist).
 */
@Composable
fun DailyScheduleCard(
    database: CairnDatabase,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val today = java.time.LocalDate.now(ZoneId.systemDefault())
    val todayStart = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val todayEnd = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val pendingActions by database.pendingActionDao()
        .observeByStatus(PendingActionStatus.PENDING)
        .collectAsState(initial = emptyList())

    val confirmedActions by database.pendingActionDao()
        .observeByStatus(PendingActionStatus.CONFIRMED)
        .collectAsState(initial = emptyList())

    val departurePlans by database.departurePlanDao()
        .observeActive()
        .collectAsState(initial = emptyList())

    // Filtrer les actions du jour
    val todayEvents = (pendingActions + confirmedActions).filter { action ->
        if (action.type != PendingActionType.CALENDAR_EVENT) return@filter false
        val payload = runCatching { org.json.JSONObject(action.payloadJson) }.getOrNull() ?: return@filter false
        val startIso = payload.optString("startIso")
        val startMillis = runCatching {
            java.time.OffsetDateTime.parse(startIso).toInstant().toEpochMilli()
        }.getOrNull() ?: return@filter false
        startMillis in todayStart until todayEnd
    }.sortedBy { java.time.OffsetDateTime.parse(org.json.JSONObject(it.payloadJson).optString("startIso")).toInstant() }

    // Filtrer les départs du jour
    val todayDepartures = departurePlans.filter { it.departureTimeMillis in todayStart until todayEnd }

    if (todayEvents.isEmpty() && todayDepartures.isEmpty()) return

    val timeFormat = SimpleDateFormat("HH:mm", Locale.FRENCH)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Agenda du jour", style = MaterialTheme.typography.titleMedium)

            // Événements agenda
            todayEvents.forEach { action ->
                val payload = org.json.JSONObject(action.payloadJson)
                val title = payload.optString("title")
                val startIso = payload.optString("startIso")
                val location = payload.optString("location").takeIf { it.isNotBlank() }
                val startMillis = java.time.OffsetDateTime.parse(startIso).toInstant().toEpochMilli()
                val time = timeFormat.format(Date(startMillis))

                ScheduleItem(
                    time = time,
                    title = title,
                    subtitle = location,
                    reminders = listOf(if (action.status == PendingActionStatus.PENDING) "À valider" else "Dans l'agenda"),
                    content = null,
                    onLink = location?.let { loc ->
                        {
                            val geoUri = "geo:0,0?q=${Uri.encode(loc)}"
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(geoUri))) }
                        }
                    },
                )
            }

            // Départs
            todayDepartures.forEach { plan ->
                val time = timeFormat.format(Date(plan.departureTimeMillis))
                val checklist = DepartureChecklists.fromCsv(plan.checklistCsv)
                val reminders = listOf(
                    "Rappels : T-${plan.wakeOffsetMin} min",
                    "T-${plan.prepOffsetMin} min",
                    "T-${plan.finalOffsetMin} min",
                )

                ScheduleItem(
                    time = time,
                    title = plan.label,
                    subtitle = plan.contextType.name.lowercase().replaceFirstChar { it.uppercase() },
                    reminders = reminders,
                    content = checklist.take(3).joinToString(" · "),
                    onLink = {
                        val geoUri = "geo:0,0?q=${Uri.encode(plan.label)}"
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(geoUri))) }
                    },
                )
            }
        }
    }
}

@Composable
private fun ScheduleItem(
    time: String,
    title: String,
    subtitle: String?,
    reminders: List<String>,
    content: String?,
    onLink: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(time, style = MaterialTheme.typography.labelLarge)
            Text(title, style = MaterialTheme.typography.bodyLarge)
        }
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            reminders.joinToString(", "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        content?.let {
            Text(it, style = MaterialTheme.typography.bodySmall)
        }
        onLink?.let {
            OutlinedButton(onClick = it) {
                Text("Itinéraire")
            }
        }
    }
}
