package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Le livre à parcourir. [search] : ce qui est écrit en bas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecipesSection(state: KitchenState, kitchen: ManageKitchen, search: String) {
    var moment by rememberSaveable { mutableStateOf<Moment?>(null) }
    var found by remember { mutableStateOf<List<BookRecipe>?>(null) }
    LaunchedEffect(search, moment, state.rules, state.avoided, state.ratings) {
        found = withContext(Dispatchers.Default) { searchBook(state, search, moment) }
    }
    val recipes = found ?: return Quiet("Ouverture du livre…")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SectionTitle("Recettes pour vous", recipes.size) }
        item {
            FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                FilterChip(moment == null, { moment = null }, { Text("Tout") })
                Moment.entries.forEach { FilterChip(moment == it, { moment = it }, { Text(it.plural) }) }
            }
        }
        if (recipes.isEmpty()) item { Quiet("Rien ne correspond. Essaie un seul aliment, ou change les réglages du foyer dans « Repas ».") }
        items(recipes, key = { it.key }) { book ->
            val recipe = moment?.let { book.recipe.copy(moment = it) } ?: book.recipe
            val stars = state.stars(recipe.name)
            val note = listOfNotNull(recipe.minutes?.let(::minutes), "$stars/5".takeIf { stars > 0 }, "combinaison".takeIf { book.combined })
            Expandable(recipe.name, note.joinToString(" · ")) {
                Ingredients(scale(recipe.ingredients, recipe.people, state.people), state.rules)
                Steps(scaleSteps(recipe.steps, recipe.people, state.people))
                Stars(recipe.name, stars, kitchen::rate)
                Button({ kitchen.planRecipe(recipe) }) { Text("Ajouter au menu") }
            }
        }
    }
}
