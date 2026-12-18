package dev.cairn.agent.domains.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * Écran de réglages Focus : heure du digest, seuils de temps d'écran par application.
 * Les packages filtrés sont gérés via le système (accès notifications).
 */
@Composable
fun FocusSettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("cairn_focus_settings", android.content.Context.MODE_PRIVATE)
    }

    var digestHour by remember {
        mutableStateOf(prefs.getInt("digest_hour", 18))
    }
    var digestMinute by remember {
        mutableStateOf(prefs.getInt("digest_minute", 0))
    }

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
                value = digestHour.toString().padStart(2, '0'),
                onValueChange = { new ->
                    val h = new.toIntOrNull()?.coerceIn(0, 23) ?: digestHour
                    digestHour = h
                    prefs.edit().putInt("digest_hour", h).apply()
                },
                label = { Text("Heure") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            OutlinedTextField(
                value = digestMinute.toString().padStart(2, '0'),
                onValueChange = { new ->
                    val m = new.toIntOrNull()?.coerceIn(0, 59) ?: digestMinute
                    digestMinute = m
                    prefs.edit().putInt("digest_minute", m).apply()
                },
                label = { Text("Minute") },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
        }

        Text(
            "Les seuils de temps d'écran se configurent dans les réglages système " +
                "(Bien-être numérique) ou via les préférences par package.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
