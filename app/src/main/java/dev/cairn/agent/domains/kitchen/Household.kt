package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private val TIMES = listOf(20, 30, 45, 60, null)

/** Où garder une copie des données, au choix de la personne. */
internal class BackupFiles(val save: () -> Unit, val restore: () -> Unit)

/** Qui mange, et ce que l'on ne propose pas. */
@Composable
internal fun Household(state: KitchenState, kitchen: ManageKitchen, backup: BackupFiles) {
    var avoided by rememberSaveable { mutableStateOf(state.avoided.joinToString(", ")) }
    var allergies by rememberSaveable { mutableStateOf(state.rules.otherAllergies.joinToString(", ")) }
    val rules = state.rules
    // Une sauvegarde restaurée ou une annulation change ces textes sans qu'on les écrive.
    LaunchedEffect(state.avoided) { if (avoided.words() != state.avoided) avoided = state.avoided.joinToString(", ") }
    LaunchedEffect(rules.otherAllergies) { if (allergies.words() != rules.otherAllergies) allergies = rules.otherAllergies.joinToString(", ") }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        Text("À table d'habitude, pour les prochains repas", style = MaterialTheme.typography.bodyMedium)
        Stepper(people(state.people), "Le foyer", { kitchen.setPeople(state.people - 1) }) { kitchen.setPeople(state.people + 1) }

        Text("Allergies", style = MaterialTheme.typography.titleSmall)
        Hint("De toute personne qui mange avec vous. Les recettes qui en contiennent, ou qui peuvent en contenir, ne sont plus proposées.")
        Chips(Allergen.entries, { it.label }, { it in rules.allergies }) { kitchen.setRules(rules.copy(allergies = rules.allergies.toggle(it))) }
        OutlinedTextField(
            allergies, { allergies = it; kitchen.setRules(rules.copy(otherAllergies = it.words())) }, Modifier.fillMaxWidth(),
            label = { Text("Une autre allergie") }, placeholder = { Text("fraise, kiwi") },
        )
        if (rules.allergies.isNotEmpty() || rules.otherAllergies.isNotEmpty())
            Hint("Lis toujours l'étiquette : Coursy ne connaît pas la composition de chaque marque.")

        Text("Régime", style = MaterialTheme.typography.titleSmall)
        Chips(Diet.entries, { it.label }, { it == rules.diet }) { kitchen.setRules(rules.copy(diet = it)) }
        Hint(rules.diet.note)
        Chips(Without.entries, { it.label }, { it in rules.without }) { kitchen.setRules(rules.copy(without = rules.without.toggle(it))) }
        if (Without.GLUTEN in rules.without || Without.MILK in rules.without)
            Hint("Pour une allergie ou une maladie cœliaque, choisis plutôt « Allergies », plus strict.")
        OutlinedTextField(
            avoided, { avoided = it; kitchen.setAvoided(it) }, Modifier.fillMaxWidth(),
            label = { Text("Aliments à ne pas proposer") }, placeholder = { Text("champignons, thon") },
        )

        Text("Temps de cuisine, au plus", style = MaterialTheme.typography.titleSmall)
        Chips(TIMES, { it?.let(::minutes) ?: "Peu importe" }, { it == rules.maxMinutes }) { kitchen.setRules(rules.copy(maxMinutes = it)) }

        val refused = state.ratings.filterValues { it.refused }
        if (refused.isNotEmpty()) Text("Plats écartés", style = MaterialTheme.typography.titleSmall)
        refused.forEach { (key, rating) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rating.name, Modifier.weight(1f))
                TextButton({ kitchen.allowAgain(key) }) { Text("Proposer à nouveau") }
            }
        }

        Text("Sauvegarde", style = MaterialTheme.typography.titleSmall)
        Hint("Si tu désinstalles Cairn ou changes de téléphone, Coursy part avec. Le fichier contient aussi vos allergies : garde-le dans un endroit à toi.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(backup.save) { Text("Sauvegarder") }
            OutlinedButton(backup.restore) { Text("Restaurer") }
        }
    }
}

private fun <T> Set<T>.toggle(item: T) = if (item in this) this - item else this + item

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Chips(choices: List<T>, label: (T) -> String, selected: (T) -> Boolean, onPick: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        choices.forEach { FilterChip(selected(it), { onPick(it) }, { Text(label(it)) }) }
    }
