package dev.cairn.agent.domains.departure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Sheet de création d'un départ : libellé, contexte, heure.
 * Utilise le parseur FR pour extraire la date/heure du texte libre.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDepartureSheet(
    database: CairnDatabase,
    parseFrenchEvent: dev.cairn.agent.domains.agenda.ParseFrenchEvent,
    onCreated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var label by remember { mutableStateOf("") }
    var contextType by remember { mutableStateOf(DepartureContext.GENERAL) }
    var expanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Nouveau départ", style = MaterialTheme.typography.titleMedium)

        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("Ex : départ pour Porvoo à 9h") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
        )

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
        ) {
            OutlinedTextField(
                value = contextType.name,
                onValueChange = {},
                readOnly = true,
                label = { Text("Contexte") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.fillMaxWidth().menuAnchor(),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DepartureContext.entries.forEach { ctx ->
                    DropdownMenuItem(
                        text = { Text(ctx.name) },
                        onClick = {
                            contextType = ctx
                            expanded = false
                        },
                    )
                }
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        Button(
            onClick = {
                val draft = parseFrenchEvent.parse(label)
                if (draft == null) {
                    error = "Impossible de détecter la date/heure. Ex : 'départ pour Porvoo à 9h'"
                    return@Button
                }
                // Parser l'ISO en millis
                val startMillis = try {
                    java.time.OffsetDateTime.parse(draft.startIso).toInstant().toEpochMilli()
                } catch (e: Exception) {
                    error = "Date invalide."
                    return@Button
                }

                val checklist = DepartureChecklists.defaults(contextType)
                val plan = DeparturePlanEntity(
                    label = draft.title.ifBlank { label },
                    contextType = contextType,
                    departureTimeMillis = startMillis,
                    checklistCsv = DepartureChecklists.toCsv(checklist),
                )

                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    database.departurePlanDao().insert(plan)
                    onCreated()
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Créer le départ")
        }
    }
}
