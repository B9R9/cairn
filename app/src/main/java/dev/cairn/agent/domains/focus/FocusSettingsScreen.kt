package dev.cairn.agent.domains.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.CairnDatabase
import java.time.LocalDate

/**
 * Réglages du temps d'écran : une limite par jour et par application.
 */
@Composable
fun FocusSettingsScreen(database: CairnDatabase, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val today = LocalDate.now().toString()
    val usage by remember(today) { database.screenUsageLogDao().observeByDate(today) }
        .collectAsState(initial = emptyList())
    var thresholds by remember { mutableStateOf(ScreenTimeThresholds.all(context)) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Temps d'écran", style = MaterialTheme.typography.titleMedium)
        // Les apps les plus utilisées du jour, plus celles qui ont déjà un seuil.
        val apps = (usage.take(8).map { it.packageName } + thresholds.keys.sorted()).distinct()
        if (apps.isEmpty()) {
            Text(
                "Aucun usage relevé aujourd'hui. Vérifie l'accès dans Diagnostic système.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        apps.forEach { app ->
            OutlinedTextField(
                value = thresholds[app]?.toString().orEmpty(),
                onValueChange = { new ->
                    if (new.isEmpty() || new.toIntOrNull() != null) {
                        ScreenTimeThresholds.set(context, app, new.toIntOrNull())
                        thresholds = ScreenTimeThresholds.all(context)
                    }
                },
                label = { Text(appLabel(context, app)) },
                placeholder = { Text("Pas de limite") },
                supportingText = { Text("${usage.find { it.packageName == app }?.minutesUsed ?: 0} min aujourd'hui") },
                suffix = { Text("min par jour") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
    }
}
