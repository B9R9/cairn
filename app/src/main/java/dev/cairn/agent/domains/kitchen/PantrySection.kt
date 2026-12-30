package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.SectionTitle

@Composable
internal fun PantrySection(state: KitchenState, kitchen: ManageKitchen, photos: ReceiptPhotos, onCook: () -> Unit) {
    val (uncounted, counted) = state.stock.sortedBy { it.food }.partition { it.quantity == null }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Quiet("Inventaire rapide : écris ou dicte en bas ce qu'il reste, et ce qui est fini. La liste s'ajuste.") }
        item { ReceiptButtons(photos) }
        if (state.stock.isNotEmpty()) item { TextButton(onCook, Modifier.padding(horizontal = 8.dp)) { Text("Que cuisiner avec ça ?") } }
        counted.groupBy { it.aisle }.toSortedMap().forEach { (aisle, items) ->
            item(key = aisle.name) { SectionTitle(aisle.label) }
            items(items, key = { it.key }) { item ->
                PantryRow(item.name, state.rules) {
                    Stepper(item.quantityLabel(), item.name, { kitchen.adjust(item.key, up = false) }) { kitchen.adjust(item.key, up = true) }
                }
            }
        }
        if (uncounted.isNotEmpty()) item { SectionTitle("Toujours là, sans compter") }
        items(uncounted, key = { it.key }) { item ->
            PantryRow(item.name, state.rules) { IconButton({ kitchen.finish(item.key) }) { Icon(Icons.Filled.Close, "Fini : ${item.name}") } }
        }
    }
}

@Composable
private fun PantryRow(name: String, rules: FoodRules, end: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            AlertText(remember(name, rules) { rules.alerts(name) })
        }
        end()
    }
}
