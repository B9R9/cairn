package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.SectionTitle
import dev.cairn.agent.domains.items.dayLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val HISTORY = 40

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MealsSection(state: KitchenState, kitchen: ManageKitchen, moment: Moment, onMoment: (Moment) -> Unit) {
    val picked = state.ideas.count { it.picked }
    val extra = remember(state) { productsToAdd(state) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showHousehold by rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SectionTitle("Repas prévus", state.planned.size) }
        if (state.planned.isEmpty()) item { Quiet("Aucun repas prévu. Choisis des idées, ou écris une recette en bas.") }
        items(state.planned, key = { "meal:${it.id}" }) { meal ->
            val rated = state.stars(meal.name).let { if (it > 0) "$it/5" else null }
            Expandable(meal.name, listOfNotNull(
                meal.day?.let { dayLabel(it, LocalDate.now()) }, meal.moment.label, people(meal.people), rated,
                "ingrédients à compléter".takeIf { meal.base.isEmpty() },
            ).joinToString(" · ")) {
                Stars(meal.name, state.stars(meal.name), kitchen::rate)
                Stepper(people(meal.people), meal.name, { kitchen.setMealPeople(meal.id, meal.people - 1) }) {
                    kitchen.setMealPeople(meal.id, meal.people + 1)
                }
                if (meal.base.isEmpty()) MissingIngredients { kitchen.setIngredients(meal.id, it) }
                Ingredients(meal.ingredients)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ kitchen.eat(meal.id) }) { Text("On l'a mangé") }
                    OutlinedButton({ kitchen.removeMeal(meal.id) }) { Text("Retirer") }
                }
            }
        }

        item { SectionTitle("Choisir la semaine") }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Moment.entries.forEach { FilterChip(moment == it, { onMoment(it) }, { Text(it.plural) }) }
                }
                val ideas = state.ideas.filter { it.recipe.moment == moment }
                OutlinedButton({ kitchen.suggest(moment) }) { Text(if (ideas.isEmpty()) "Proposer des idées" else "D'autres idées") }
            }
        }
        items(state.ideas.filter { it.recipe.moment == moment }, key = { "idea:${it.recipe.name}" }) { (recipe, chosen) ->
            Row {
                Checkbox(
                    chosen, { kitchen.pick(recipe.name, it) },
                    Modifier.padding(top = 6.dp, start = 4.dp).semantics { contentDescription = "Choisir : ${recipe.name}" },
                )
                Expandable(recipe.name, remember(state) { reasonFor(recipe, state) }, Modifier.weight(1f), start = 4) {
                    Ingredients(scale(recipe.ingredients, recipe.people, state.people))
                    TextButton({ kitchen.refuse(recipe.name) }) { Text("Pas pour nous") }
                }
            }
        }
        if (state.ideas.isNotEmpty()) item {
            FlowRow(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                Button(kitchen::planPicked, enabled = picked > 0) {
                    Text(if (picked == 0) "Coche des repas" else "Ajouter $picked repas · $extra produits de plus")
                }
                TextButton(kitchen::clearIdeas) { Text("Effacer les idées") }
            }
        }

        if (state.eaten.isNotEmpty()) {
            item { Toggle("Repas déjà mangés", state.eaten.size, showHistory) { showHistory = !showHistory } }
            if (showHistory) items(state.eaten.take(HISTORY), key = { "eaten:${it.id}" }) { meal ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(meal.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        eatenOn(meal.eatenAt!!), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Stars(meal.name, state.stars(meal.name), kitchen::rate)
                        TextButton({ kitchen.again(meal.id) }) { Text("Refaire") }
                    }
                }
            }
        }

        item { Toggle("Le foyer", null, showHousehold) { showHousehold = !showHousehold } }
        if (showHousehold) item { Household(state, kitchen) }
    }
}

@Composable
private fun MissingIngredients(onSave: (String) -> Boolean) {
    var text by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Ingrédients") },
        placeholder = { Text("400 g pâtes, 2 boîtes tomates concassées") },
    )
    OutlinedButton({ if (onSave(text)) text = "" }, enabled = text.isNotBlank()) { Text("Ajouter à la liste") }
}

@Composable
private fun Household(state: KitchenState, kitchen: ManageKitchen) {
    var avoided by rememberSaveable { mutableStateOf(state.avoided.joinToString(", ")) }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        Text("À table d'habitude, pour les prochains repas", style = MaterialTheme.typography.bodyMedium)
        Stepper(people(state.people), "Le foyer", { kitchen.setPeople(state.people - 1) }) { kitchen.setPeople(state.people + 1) }
        OutlinedTextField(
            avoided, { avoided = it; kitchen.setAvoided(it) }, Modifier.fillMaxWidth(),
            label = { Text("Aliments à ne pas proposer") }, placeholder = { Text("champignons, thon") },
        )
        val refused = state.ratings.filterValues { it.refused }
        if (refused.isNotEmpty()) Text("Plats écartés", style = MaterialTheme.typography.bodyMedium)
        refused.forEach { (key, rating) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(rating.name, Modifier.weight(1f))
                TextButton({ kitchen.allowAgain(key) }) { Text("Proposer à nouveau") }
            }
        }
    }
}

private fun people(count: Int) = if (count == 1) "1 personne" else "$count personnes"

private val DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private fun eatenOn(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DAY)

@Composable
private fun Toggle(title: String, count: Int?, open: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(end = 16.dp), verticalAlignment = Alignment.Bottom) {
        Row(Modifier.weight(1f)) { SectionTitle(title, count) }
        Arrow(open)
    }
}

@Composable
private fun Arrow(open: Boolean) = Icon(
    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "Replier" else "Déplier",
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Expandable(title: String, note: String?, modifier: Modifier = Modifier, start: Int = 16, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 60.dp).padding(start = start.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Arrow(open)
        }
        if (open) Column(Modifier.padding(start = start.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp)) { content() }
    }
}

@Composable
private fun Ingredients(items: List<Ingredient>) = items.forEach {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(it.name, style = MaterialTheme.typography.bodyMedium)
        Text(it.quantityLabel(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** [about] : ce que l'on règle, pour les lecteurs d'écran. */
@Composable
internal fun Stepper(label: String, about: String, onLess: () -> Unit, onMore: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onLess, Modifier.semantics { contentDescription = "Moins : $about" }) { Text("−") }
        Text(label, style = MaterialTheme.typography.bodyMedium)
        TextButton(onMore, Modifier.semantics { contentDescription = "Plus : $about" }) { Text("+") }
    }
}
