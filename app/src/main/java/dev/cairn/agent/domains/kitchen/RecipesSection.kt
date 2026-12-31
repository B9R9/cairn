package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.SectionTitle
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Une place de la semaine à remplir. */
internal data class Slot(val day: LocalDate, val moment: Moment)

/** Le livre à parcourir. [search] : ce qui est écrit en bas. [slot] : le repas que l'on cherche, s'il est décidé. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipesSection(
    state: KitchenState,
    kitchen: ManageKitchen,
    search: String,
    slot: Slot?,
    /** Seulement ce que le placard permet. */
    fromStock: Boolean,
    onFromStock: (Boolean) -> Unit,
    onForget: () -> Unit,
    onPlanned: () -> Unit,
) {
    var moment by rememberSaveable(slot) { mutableStateOf(slot?.moment) }
    var found by remember { mutableStateOf<List<Feasible>?>(null) }
    LaunchedEffect(search, moment, fromStock, state.rules, state.avoided, state.ratings, state.stock) {
        found = withContext(Dispatchers.Default) {
            val matching = searchBook(state, search, moment)
            if (fromStock) withStock(state, matching) else matching.map { Feasible(it, emptyList()) }
        }
    }
    // Hors de la liste : on garde sous les yeux le repas que l'on cherche.
    if (slot != null) Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Pour ${mealTime(slot.day, slot.moment, LocalDate.now())}", Modifier.weight(1f))
        TextButton(onForget) { Text("Annuler") }
    }
    val recipes = found ?: return Quiet("Ouverture du livre…")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SectionTitle("Recettes pour vous", recipes.size) }
        item {
            FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                FilterChip(fromStock, { onFromStock(!fromStock) }, { Text("Avec ce qu'on a") })
                FilterChip(moment == null, { moment = null }, { Text("Tout") })
                Moment.entries.forEach { FilterChip(moment == it, { moment = it }, { Text(it.plural) }) }
            }
        }
        if (recipes.isEmpty()) item {
            Quiet(
                if (fromStock) "Pas assez d'aliments au placard pour une recette. Photographie un ticket, ou écris ce qu'il reste dans « Placard »."
                else "Rien ne correspond. Essaie un seul aliment, ou change les réglages du foyer dans « Semaine »."
            )
        }
        items(recipes, key = { it.book.key }) { (book, missing) ->
            val recipe = moment?.let { book.recipe.copy(moment = it) } ?: book.recipe
            val stars = state.stars(recipe.name)
            val note = listOfNotNull(recipe.minutes?.let(::minutes), "$stars/5".takeIf { stars > 0 }, "combinaison".takeIf { book.combined },
                (if (missing.isEmpty()) "tout est à la maison" else "manque : ${missing.joinToString()}").takeIf { fromStock })
            Expandable(recipe.name, note.joinToString(" · "), leading = { DishArt(recipe.name, recipe.ingredients, 52.dp, Modifier.padding(end = 12.dp)) }) {
                Ingredients(scale(recipe.ingredients, recipe.people, state.people), state.rules)
                Steps(scaleSteps(recipe.steps, recipe.people, state.people))
                Stars(recipe.name, stars, kitchen::rate)
                Button({
                    if (slot == null) kitchen.planRecipe(recipe)
                    else { kitchen.planRecipe(recipe.copy(moment = slot.moment), slot.day); onPlanned() }
                }) { Text(if (slot == null) "Ajouter au menu" else "Choisir ce plat") }
            }
        }
    }
}
