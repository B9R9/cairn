package dev.cairn.agent.domains.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.ScreenUsageLogEntity
import java.time.LocalDate
import java.time.ZoneId

/**
 * Carte Focus sur l'onglet Aujourd'hui :
 * top 3 temps d'écran + compteur de notifications en attente de digest.
 */
@Composable
fun FocusDashboardCard(
    database: CairnDatabase,
    onReadDigestNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now(ZoneId.systemDefault()).toString()
    var usageLogs by remember { mutableStateOf<List<ScreenUsageLogEntity>>(emptyList()) }

    val pendingNotifications by database.queuedNotificationDao()
        .observePending()
        .collectAsState(initial = emptyList())

    LaunchedEffect(today) {
        usageLogs = database.screenUsageLogDao().byDate(today)
    }

    val top3 = usageLogs.take(3)
    val pendingCount = pendingNotifications.size

    if (top3.isEmpty() && pendingCount == 0) return

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Focus du jour", style = MaterialTheme.typography.titleMedium)

            if (top3.isNotEmpty()) {
                Text("Temps d'écran", style = MaterialTheme.typography.labelMedium)
                top3.forEach { log ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(log.packageName, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${log.minutesUsed} min",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (pendingCount > 0) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "$pendingCount notification(s) en attente",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = onReadDigestNow) {
                        Text("Lire")
                    }
                }
            }
        }
    }
}
