package dev.cairn.agent.domains.kitchen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.dayLabel
import java.time.LocalDate

private const val CHOICES = 14L

/** Un plat prévu, à suivre en cuisinant. L'écran reste allumé. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MealPage(meal: Meal, state: KitchenState, kitchen: ManageKitchen, today: LocalDate, modifier: Modifier, onBack: () -> Unit) {
    var done by rememberSaveable(meal.id) { mutableStateOf(emptyList<Int>()) }
    var writing by rememberSaveable(meal.id) { mutableStateOf<String?>(null) }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { if (writing != null) writing = null else onBack() }

    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), Arrangement.spacedBy(6.dp)) {
        TextButton(onBack) { Text("‹ La semaine") }
        DishArt(meal.name, meal.ingredients, 148.dp, Modifier.align(Alignment.CenterHorizontally))
        Text(meal.name, style = MaterialTheme.typography.headlineSmall)
        meal.minutes?.let { Text(minutes(it), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        AlertText(remember(meal, state.rules) { state.rules.alerts(meal.name, meal.ingredients) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayMenu(meal.day, today) { kitchen.moveMeal(meal.id, it, meal.moment) }
            Moment.entries.forEach { FilterChip(meal.moment == it, { kitchen.moveMeal(meal.id, meal.day, it) }, { Text(it.label) }) }
        }

        Title("Étapes")
        val draft = writing
        if (draft != null) {
            OutlinedTextField(draft, { writing = it }, Modifier.fillMaxWidth(), label = { Text("Une étape par ligne") }, minLines = 5)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ kitchen.setSteps(meal.id, draft); writing = null; done = emptyList() }) { Text("Enregistrer") }
                TextButton({ writing = null }) { Text("Annuler") }
            }
        } else {
            if (meal.steps.isEmpty()) Text("Je n'ai pas les étapes de ce plat.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            meal.steps.forEachIndexed { i, step ->
                StepRow(step, i in done) { done = if (i in done) done - i else done + i }
            }
            TextButton({ writing = meal.steps.joinToString("\n") }) {
                Text(if (meal.steps.isEmpty()) "Écrire les étapes" else "Modifier les étapes")
            }
        }

        Title("Ingrédients")
        Stepper(people(meal.people), meal.name, { kitchen.setMealPeople(meal.id, meal.people - 1) }) {
            kitchen.setMealPeople(meal.id, meal.people + 1)
        }
        if (meal.base.isEmpty()) MissingIngredients { kitchen.setIngredients(meal.id, it) }
        Ingredients(meal.ingredients, state.rules)

        Title("Votre note")
        Stars(meal.name, state.stars(meal.name), kitchen::rate)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ kitchen.eat(meal.id) }) { Text("On l'a mangé") }
            OutlinedButton({ kitchen.removeMeal(meal.id) }) { Text("Retirer") }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun StepRow(step: String, done: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(done, null, Modifier.padding(end = 12.dp))
        Text(
            step, style = MaterialTheme.typography.bodyLarge,
            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (done) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun DayMenu(day: LocalDate?, today: LocalDate, onDay: (LocalDate?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ open = true }) { Text(day?.let { dayLabel(it, today) } ?: "Sans jour") }
        DropdownMenu(open, { open = false }) {
            (listOf(null) + (0 until CHOICES).map(today::plusDays)).forEach { choice ->
                DropdownMenuItem({ Text(choice?.let { dayLabel(it, today) } ?: "Sans jour") }, { open = false; onDay(choice) })
            }
        }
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
