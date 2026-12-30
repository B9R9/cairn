package dev.cairn.agent.domains.kitchen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.SectionTitle

/** Rien n'entre au placard avant d'avoir été relu ici. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReceiptReview(lines: List<ReceiptLine>, kitchen: ManageKitchen, modifier: Modifier = Modifier) {
    BackHandler(onBack = kitchen::dropReceipt)
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { SectionTitle("Vérifie le ticket", lines.size) }
        item { Quiet("Corrige ce qui est faux. Retire les articles que tu as déjà rangés, sinon ils compteraient deux fois.") }
        items(lines, key = { it.id }) { line ->
            Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp)) {
                val doubt = if (line.unknown) " · pas reconnu" else if (line.estimated) " · quantité estimée" else ""
                Text(
                    line.ticket + doubt, style = MaterialTheme.typography.bodySmall,
                    color = if (doubt.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        line.name, { kitchen.editReceipt(line.copy(name = it)) },
                        Modifier.weight(1f).semantics { contentDescription = "Nom : ${line.ticket}" }, singleLine = true,
                    )
                    OutlinedTextField(
                        line.amount, { kitchen.editReceipt(line.copy(amount = it, estimated = false)) },
                        Modifier.width(80.dp).semantics { contentDescription = "Quantité : ${line.ticket}" }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                    UnitPicker(line) { kitchen.editReceipt(line.copy(unit = it)) }
                    IconButton({ kitchen.removeReceiptLine(line.id) }) { Icon(Icons.Filled.Close, "Retirer : ${line.ticket}") }
                }
            }
        }
        item {
            FlowRow(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Button(kitchen::storeReceipt, enabled = lines.isNotEmpty()) { Text("Mettre au placard") }
                TextButton(kitchen::dropReceipt) { Text("Abandonner") }
            }
        }
    }
}

@Composable
private fun UnitPicker(line: ReceiptLine, onPick: (MeasureUnit) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton({ open = true }, Modifier.semantics { contentDescription = "Unité : ${line.ticket}" }) { Text(line.unit.label) }
        DropdownMenu(open, { open = false }) {
            MeasureUnit.entries.forEach { unit -> DropdownMenuItem({ Text(unit.label) }, { open = false; onPick(unit) }) }
        }
    }
}
