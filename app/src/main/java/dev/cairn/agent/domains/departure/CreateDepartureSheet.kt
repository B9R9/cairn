package dev.cairn.agent.domains.departure

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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

/**
 * Formulaire de création d'un départ : texte libre avec l'heure, et contexte pour la checklist.
 * L'appelant enregistre le départ reçu dans [onCreate].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateDepartureSheet(
    parseDeparture: ParseDeparture,
    onCreate: (DeparturePlanEntity) -> Unit,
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
                when (val parsed = parseDeparture.parse(label, contextType)) {
                    is ParsedDeparture.Invalid -> error = parsed.message
                    is ParsedDeparture.Ready -> onCreate(parsed.plan)
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Créer le départ")
        }
    }
}
