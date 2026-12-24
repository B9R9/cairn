package dev.cairn.agent.domains.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import java.time.LocalTime

/**
 * Écran de réglages Focus : heure du digest, seuils de temps d'écran par application.
 * Les packages filtrés sont gérés via le système (accès notifications).
 */
@Composable
fun FocusSettingsScreen(database: CairnDatabase, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var digestTime by remember { mutableStateOf(FocusSettings.digestTime(context)) }
    fun updateDigestTime(time: LocalTime) {
        digestTime = time
        FocusSettings.setDigestTime(context, time)
        FocusSchedule.realignDigest(context)
    }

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
        Text("Réglages Focus", style = MaterialTheme.typography.headlineSmall)

        Text("Heure du digest", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = digestTime.hour.toString().padStart(2, '0'),
                onValueChange = { new ->
                    new.toIntOrNull()?.let { updateDigestTime(digestTime.withHour(it.coerceIn(0, 23))) }
                },
                label = { Text("Heure") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = digestTime.minute.toString().padStart(2, '0'),
                onValueChange = { new ->
                    new.toIntOrNull()?.let { updateDigestTime(digestTime.withMinute(it.coerceIn(0, 59))) }
                },
                label = { Text("Minute") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
        }

        Text("Seuils de temps d'écran", style = MaterialTheme.typography.titleMedium)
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
                placeholder = { Text("Pas de seuil") },
                suffix = { Text("min par jour") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
        }
    }
}
