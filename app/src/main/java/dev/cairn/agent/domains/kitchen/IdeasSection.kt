package dev.cairn.agent.domains.kitchen

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Un plat à la fois : la carte part à droite pour oui, à gauche pour non. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun IdeasSection(state: KitchenState, kitchen: ManageKitchen, onPlanned: () -> Unit) {
    var moment by rememberSaveable { mutableStateOf(Moment.DINNER) }
    var previous by rememberSaveable { mutableStateOf<String?>(null) }
    val ideas = state.ideas.filter { it.recipe.moment == moment }
    val open = ideas.filter { !it.picked && !it.passed }
    val picked = state.ideas.filter { it.picked }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Moment.entries.filter { it.ideas > 0 }.forEach { FilterChip(moment == it, { moment = it }, { Text(it.plural) }) }
        }
        val idea = open.firstOrNull()
        if (idea == null) {
            Text(
                if (ideas.isEmpty()) "Un plat à la fois, choisi selon vos goûts, votre placard et la saison." else "Tu as tout vu.",
                style = MaterialTheme.typography.bodyLarge,
            )
            Button({ previous = null; kitchen.suggest(moment) }) { Text(if (ideas.isEmpty()) "Proposer des idées" else "D'autres idées") }
        } else {
            key(idea.recipe.name) {
                IdeaCard(idea.recipe, state, onRefuse = { kitchen.refuse(idea.recipe.name) }) { yes ->
                    previous = idea.recipe.name
                    kitchen.pick(idea.recipe.name, yes)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (open.size == 1) "Dernière idée" else "Encore ${open.size} idées", Modifier.padding(vertical = 14.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (ideas.count { it.picked } < WEEK && moment in DAILY) TextButton({ kitchen.pickForMe(moment) }) { Text("Choisis pour moi") }
            }
        }
        previous?.takeIf { name -> ideas.any { it.recipe.name == name && (it.picked || it.passed) } }?.let { name ->
            TextButton({ kitchen.reopenIdea(name); previous = null }) { Text("Revenir à la carte d'avant") }
        }

        if (picked.isNotEmpty()) {
            val extra = remember(state) { productsToAdd(state) }
            Text(if (picked.size == 1) "1 plat choisi" else "${picked.size} plats choisis", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                picked.forEach { (recipe) ->
                    InputChip(
                        true, { kitchen.pick(recipe.name, false) }, { Text("${recipe.name} ✕") },
                        Modifier.semantics { contentDescription = "Enlever : ${recipe.name}" },
                    )
                }
            }
            Button({ kitchen.planPicked(); onPlanned() }) { Text("Mettre dans la semaine · $extra produits de plus") }
        }
    }
}

private const val DECIDED = 0.3f
private const val FLING = 1200f

@Composable
private fun IdeaCard(recipe: Recipe, state: KitchenState, onRefuse: () -> Unit, onDecide: (Boolean) -> Unit) {
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    var leaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun leave(yes: Boolean) {
        if (leaving) return
        leaving = true
        scope.launch {
            offset.animateTo(width * if (yes) 1.3f else -1.3f)
            onDecide(yes)
        }
    }

    Card(
        Modifier.fillMaxWidth().onSizeChanged { width = maxOf(1, it.width) }
            .graphicsLayer { translationX = offset.value; rotationZ = offset.value / width * 12 }
            .draggable(
                rememberDraggableState { delta -> if (!leaving) scope.launch { offset.snapTo(offset.value + delta) } }, Orientation.Horizontal,
                onDragStopped = { speed ->
                    val far = abs(offset.value) > width * DECIDED
                    val thrown = abs(speed) > FLING && speed * offset.value > 0
                    if (far || thrown) leave(offset.value > 0) else if (!leaving) scope.launch { offset.animateTo(0f) }
                },
            ),
    ) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            DishArt(recipe.name, recipe.ingredients, 148.dp, Modifier.align(Alignment.CenterHorizontally))
            Text(recipe.name, style = MaterialTheme.typography.headlineSmall)
            recipe.minutes?.let { Text(minutes(it), style = MaterialTheme.typography.bodyMedium) }
            Text(
                recipe.ingredients.filter { it.quantity != null }.joinToString { it.name }, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            remember(state, recipe) { reasonFor(recipe, state) }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Expandable("Voir la recette", null, start = 0) {
                Ingredients(scale(recipe.ingredients, recipe.people, state.people), state.rules)
                Steps(scaleSteps(recipe.steps, recipe.people, state.people))
                TextButton(onRefuse) { Text("Ne plus jamais proposer") }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ leave(false) }, Modifier.weight(1f)) { Text("Non") }
                Button({ leave(true) }, Modifier.weight(1f)) { Text("Oui, on le fait") }
            }
        }
    }
}
