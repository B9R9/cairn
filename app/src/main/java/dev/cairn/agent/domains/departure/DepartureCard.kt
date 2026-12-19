package dev.cairn.agent.domains.departure

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Carte des départs actifs sur l'onglet Aujourd'hui.
 * Affiche le prochain départ avec un bouton « Itinéraire » qui ouvre Google Maps.
 */
@Composable
fun DepartureCard(
    database: CairnDatabase,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val plans by database.departurePlanDao()
        .observeActive()
        .collectAsState(initial = emptyList())

    val nextPlan = plans.firstOrNull() ?: return

    val timeFormat = SimpleDateFormat("HH:mm", Locale.FRENCH)
    val departureTime = timeFormat.format(Date(nextPlan.departureTimeMillis))
    val checklist = DepartureChecklists.fromCsv(nextPlan.checklistCsv)

    Card(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Prochain départ", style = MaterialTheme.typography.labelMedium)
            Text(
                "${nextPlan.label} à $departureTime",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                nextPlan.contextType.name.lowercase().replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (checklist.isNotEmpty()) {
                Text(
                    checklist.take(3).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                )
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
                    onClick = {
                        // Annuler le départ
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            database.departurePlanDao().setActive(nextPlan.id, false)
                        }
                    }
                ) {
                    Text("Annuler")
                }
            }
        }
    }
}
