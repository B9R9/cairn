package dev.cairn.agent.domains.departure

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.CairnDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Carte des départs actifs sur l'onglet Aujourd'hui.
 * Affiche le prochain départ, sa checklist cochable et un bouton « Itinéraire » qui ouvre Google Maps.
 */
@Composable
fun DepartureCard(
    database: CairnDatabase,
    onCancel: (DeparturePlanEntity) -> Unit,
    onCheck: (planId: Long, item: String, checked: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val plans by database.departurePlanDao()
        .observeActive()
        .collectAsState(initial = emptyList())

    val nextPlan = plans.firstOrNull { it.departureTimeMillis > System.currentTimeMillis() } ?: return

    val timeFormat = SimpleDateFormat("EEEE d MMMM 'à' HH:mm", Locale.FRENCH)
    val departureTime = timeFormat.format(Date(nextPlan.departureTimeMillis))
    val checklist = DepartureChecklists.items(nextPlan.checklistCsv)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Prochain départ", style = MaterialTheme.typography.labelMedium)
            Text(
                "${nextPlan.label}, $departureTime",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                nextPlan.contextType.name.lowercase().replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            checklist.forEach { item ->
                Row(
                    Modifier.fillMaxWidth().toggleable(item.checked, role = Role.Checkbox) { checked ->
                        onCheck(nextPlan.id, item.label, checked)
                    }.padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = item.checked, onCheckedChange = null)
                    Text(item.label, style = MaterialTheme.typography.bodyMedium)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val geoUri = "geo:0,0?q=${Uri.encode(nextPlan.label)}"
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUri))
                        runCatching { context.startActivity(intent) }
                    }
                ) {
                    Text("Itinéraire")
                }
                OutlinedButton(
                    onClick = { onCancel(nextPlan) }
                ) {
                    Text("Annuler")
                }
            }
        }
    }
}
