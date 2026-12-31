package dev.cairn.agent.domains.kitchen

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.SectionTitle
import dev.cairn.agent.domains.items.dayLabel
import dev.cairn.agent.domains.items.longDayLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private const val HISTORY = 40

@Composable
internal fun WeekSection(
    state: KitchenState,
    kitchen: ManageKitchen,
    today: LocalDate,
    onOpen: (Meal) -> Unit,
    /** Une place vide, à remplir depuis le livre. */
    onChoose: (LocalDate, Moment) -> Unit,
    onIdeas: () -> Unit,
    backup: BackupFiles,
) {
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showHousehold by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val planned = state.planned
    val late = planned.filter { it.day != null && it.day < today }
    val (waiting, anytime) = planned.filter { it.day == null }.partition { it.moment in DAILY }
    val last = maxOf(today.plusDays(WEEK - 1L), planned.mapNotNull { it.day }.maxOrNull() ?: today)
    val days = generateSequence(today) { it.plusDays(1) }.takeWhile { it <= last }.toList()
    // Le titre et la bande des jours, puis les groupes sans jour à venir.
    val before = 2 + (if (late.isEmpty()) 0 else 1) + (if (waiting.isEmpty()) 0 else 1)

    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            SectionTitle("Repas prévus", planned.size)
            if (planned.isEmpty()) {
                Quiet("Choisis des idées, ou écris un plat en bas.")
                Button(onIdeas, Modifier.padding(horizontal = 16.dp)) { Text("Voir des idées") }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                days.forEachIndexed { i, day ->
                    DayChip(day, planned.count { it.day == day }, day == today) { scope.launch { list.animateScrollToItem(before + i) } }
                }
            }
        }
        if (late.isNotEmpty()) item {
            SectionTitle("À confirmer")
            late.forEach { MealRow(it, state, "${dayLabel(it.day!!, today)} · ${it.moment.label}", onOpen) }
        }
        if (waiting.isNotEmpty()) item {
            SectionTitle("Pas encore de jour")
            waiting.forEach { MealRow(it, state, it.moment.label, onOpen) }
            OutlinedButton(kitchen::spreadMeals, Modifier.padding(horizontal = 16.dp)) { Text("Répartir sur les jours libres") }
        }
        items(days, key = { it.toString() }) { day ->
            SectionTitle(dayLabel(day, today))
            Moment.entries.sortedBy(DAY_ORDER::indexOf).forEach { moment ->
                val meals = planned.filter { it.day == day && it.moment == moment }
                meals.forEach { MealRow(it, state, moment.label, onOpen) }
                if (meals.isEmpty() && moment in DAILY) TextButton(
                    { onChoose(day, moment) },
                    Modifier.padding(horizontal = 8.dp).semantics { contentDescription = "Choisir un plat, ${mealTime(day, moment, today)}" },
                ) { Text("+ ${moment.label}") }
            }
        }
        if (anytime.isNotEmpty()) item {
            SectionTitle("Quand vous voulez")
            anytime.forEach { MealRow(it, state, it.moment.label, onOpen) }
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
        if (showHousehold) item { Household(state, kitchen, backup) }
    }
}

private val DAY_ORDER = listOf(Moment.BREAKFAST, Moment.LUNCH, Moment.DINNER, Moment.DESSERT)

@Composable
private fun DayChip(day: LocalDate, meals: Int, today: Boolean, onClick: () -> Unit) {
    val spoken = "${longDayLabel(day)}, $meals repas"
    Column(
        Modifier.clickable(onClickLabel = "Aller à ce jour", onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp)
            .clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val color = if (today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        Text(SHORT_DAY.format(day).trimEnd('.'), style = MaterialTheme.typography.labelSmall, color = color)
        Text("${day.dayOfMonth}", style = MaterialTheme.typography.titleMedium, color = color)
        Text("•".repeat(minOf(meals, 3)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun MealRow(meal: Meal, state: KitchenState, at: String, onOpen: (Meal) -> Unit) {
    val alerts = remember(meal, state.rules) { state.rules.alerts(meal.name, meal.ingredients) }
    val stars = state.stars(meal.name)
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(meal) }.heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        DishArt(meal.name, meal.ingredients, 52.dp)
        Column(Modifier.weight(1f)) {
            Text(meal.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                listOfNotNull(at, meal.minutes?.let(::minutes), "$stars/5".takeIf { stars > 0 }, "ingrédients à compléter".takeIf { meal.base.isEmpty() })
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AlertText(alerts)
        }
    }
}

internal fun people(count: Int) = if (count == 1) "1 personne" else "$count personnes"

private val DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)
private val SHORT_DAY = DateTimeFormatter.ofPattern("EEE", Locale.FRENCH)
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

internal fun minutes(count: Int) = "$count min"

@Composable
internal fun Expandable(
    title: String, note: String?, modifier: Modifier = Modifier, start: Int = 16, alerts: List<Alert> = emptyList(),
    leading: @Composable () -> Unit = {}, content: @Composable () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.heightIn(min = 60.dp).padding(start = start.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading()
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AlertText(alerts)
            }
            Arrow(open)
        }
        if (open) Column(Modifier.padding(start = start.dp, end = 16.dp, bottom = 12.dp), Arrangement.spacedBy(4.dp)) { content() }
    }
}

@Composable
internal fun Ingredients(items: List<Ingredient>, rules: FoodRules) = items.forEach { item ->
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyMedium)
            AlertText(remember(item.name, rules) { rules.alerts(item.name) })
        }
        Text(item.quantityLabel(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun Steps(steps: List<String>) {
    if (steps.isEmpty()) return
    Text("Préparation", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    steps.forEachIndexed { i, step -> Text("${i + 1}. $step", style = MaterialTheme.typography.bodyMedium) }
}

@Composable
internal fun AlertText(alerts: List<Alert>) {
    if (alerts.isNotEmpty()) Text(
        "Allergie, ${alerts.text()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
    )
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
