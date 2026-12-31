package dev.cairn.agent.domains.items

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.agenda.CalendarEvents
import dev.cairn.agent.domains.departure.DepartureChecklists
import dev.cairn.agent.domains.departure.DeparturePlanEntity
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.kitchen.kitchenTarget
import dev.cairn.agent.domains.sharing.RespondButtons
import dev.cairn.agent.domains.sharing.Response
import java.time.LocalDate
import java.time.ZoneId

internal class DetailActions(
    val back: () -> Unit,
    val edit: () -> Unit,
    val delete: () -> Unit,
    /** Ajoute une action rattachée à cette note. */
    val addAction: () -> Unit,
    val openInObsidian: (docUri: String) -> Unit,
    /** Range le texte de cette note dans Coursy. */
    val sendToKitchen: (KitchenTarget) -> Unit,
    val respond: (Response) -> Unit,
    val check: (plan: DeparturePlanEntity, label: String, checked: Boolean) -> Unit,
)

/** Une entrée en grand. [feed] sert à retrouver la note d'origine et les actions rattachées. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DetailScreen(
    entry: FeedEntry,
    feed: List<FeedEntry>,
    today: LocalDate,
    zone: ZoneId,
    list: FeedActions,
    actions: DetailActions,
) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    BackHandler(onBack = actions.back)

    val item = (entry as? FeedEntry.Own)?.item
    val own = feed.filterIsInstance<FeedEntry.Own>()
    val children = own.filter { item != null && it.item.parentId == item.id }
        .sortedWith(compareBy<FeedEntry.Own> { it.item.done }.thenByDescending { it.importance }.thenBy { it.item.createdAt })
    val parent = item?.parentId?.let { id -> own.find { it.item.id == id } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(kindLabel(entry), style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(actions.back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
                },
                actions = {
                    if (entry !is FeedEntry.Event) {
                        IconButton(actions.edit) { Icon(Icons.Filled.Edit, "Modifier") }
                        IconButton({ confirmDelete = true }) { Icon(Icons.Filled.Delete, "Supprimer") }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
                    SelectionContainer { Text(entry.title, style = MaterialTheme.typography.headlineSmall) }
                    detailFacts(entry, today, zone).forEach { (label, value) ->
                        Column {
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(value, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    if ((entry as? FeedEntry.Own)?.awaitsMe == true) RespondButtons(actions.respond)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (entry) {
                            is FeedEntry.Own -> if (item!!.kind == ItemKind.ACTION && !entry.awaitsMe) {
                                Button({ list.setDone(item, !item.done) }) { Text(if (item.done) "À refaire" else "Marquer comme fait") }
                            }
                            is FeedEntry.Proposal -> Button({ list.validate(entry) }) { Text("Ajouter à l'agenda") }
                            is FeedEntry.Event -> Button({ context.open(CalendarEvents.openIntent(entry.event)) }) {
                                Text("Modifier dans l'agenda")
                            }
                            is FeedEntry.Departure, is FeedEntry.Reminder -> Unit
                        }
                        item?.takeIf { !it.done }?.let { remember(it) { kitchenTarget(it.title + "\n" + it.details) } }?.let { target ->
                            OutlinedButton({ actions.sendToKitchen(target) }) { Text("Ajouter à Coursy : ${target.label.lowercase()}") }
                        }
                        links(entry).forEach { link -> OutlinedButton({ context.open(link) }) { Text(link.label) } }
                        item?.docUri?.let { uri ->
                            OutlinedButton({ actions.openInObsidian(uri) }) { Text("Ouvrir dans Obsidian") }
                        }
                    }
                    val body = item?.details ?: (entry as? FeedEntry.Event)?.event?.description
                    if (!body.isNullOrBlank()) {
                        SelectionContainer { Text(body, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
            }

            if (entry is FeedEntry.Departure) {
                item { SectionTitle("À emporter") }
                items(DepartureChecklists.items(entry.plan.checklistCsv)) { thing ->
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(thing.checked, role = Role.Checkbox) { actions.check(entry.plan, thing.label, it) }
                            .padding(horizontal = 16.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        Checkbox(thing.checked, null)
                        Text(thing.label)
                    }
                }
            }

            if (parent != null) {
                item { SectionTitle("Vient de la note") }
                item { FeedRow(parent, today, zone, list) }
            }
            if (item?.kind == ItemKind.NOTE) {
                item { SectionTitle("Actions à faire") }
                items(children, key = { it.key }) { FeedRow(it, today, zone, list) }
                item {
                    TextButton(actions.addAction, Modifier.padding(horizontal = 8.dp)) { Text("Ajouter une action") }
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Supprimer « ${entry.title} » ?") },
            text = deleteWarning(entry, children.size)?.let { { Text(it) } },
            confirmButton = { TextButton({ confirmDelete = false; actions.delete() }) { Text("Supprimer") } },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Annuler") } },
        )
    }
}

private fun kindLabel(entry: FeedEntry): String = when (entry) {
    is FeedEntry.Own -> if (entry.item.kind == ItemKind.NOTE) "Note" else "Action"
    is FeedEntry.Proposal -> "Rendez-vous à valider"
    is FeedEntry.Departure -> "Départ"
    is FeedEntry.Event -> "Agenda"
    is FeedEntry.Reminder -> "Rappel"
}

private fun detailFacts(entry: FeedEntry, today: LocalDate, zone: ZoneId): List<Pair<String, String>> = buildList {
    fun moment(millis: Long, hasTime: Boolean) = whenLabel(millis, hasTime, today, zone)
    when (entry) {
        is FeedEntry.Own -> {
            entry.item.dueAt?.let {
                add((if (entry.item.kind == ItemKind.ACTION) "Échéance" else "Date") to moment(it, entry.item.dueHasTime))
            }
            Repeat.parse(entry.item.repeat)?.let { add("Répétition" to it.label()) }
            if (entry.importance != Importance.NORMAL) add("Importance" to entry.importance.label)
            if (entry.item.shared || entry.people.isNotEmpty()) {
                add("Visibilité" to if (entry.item.shared) "Partagé, connexion simulée" else "Privé")
            }
            if (entry.people.isNotEmpty() || entry.author != null) {
                add("Personnes" to entry.sharingLabels.joinToString("\n"))
            }
            val source = when (entry.item.source) {
                ItemSource.MANUAL -> ""
                ItemSource.VOICE -> ", par la voix"
                ItemSource.CLIPBOARD -> ", depuis le presse-papiers"
                ItemSource.BRAINSTORM -> ", pendant un brainstorming"
            }
            add("Ajouté" to moment(entry.createdAt, true) + source)
        }
        is FeedEntry.Proposal -> {
            add("Quand" to "${moment(entry.at, true)}, ${durationLabel(entry.draft.durationMin)}")
            Repeat.parse(entry.draft.repeat)?.let { add("Répétition" to it.label()) }
            entry.draft.location?.let { add("Lieu" to it) }
        }
        is FeedEntry.Departure -> {
            add("Départ" to moment(entry.at, true))
            add("Contexte" to entry.plan.contextType.label)
            val plan = entry.plan
            add("Rappels vocaux" to "${plan.wakeOffsetMin}, ${plan.prepOffsetMin} et ${plan.finalOffsetMin} min avant")
        }
        is FeedEntry.Reminder -> add("Date" to moment(entry.at, false))
        is FeedEntry.Event -> {
            val event = entry.event
            val days = if (event.firstDay == event.lastDay) dayLabel(event.firstDay, today)
            else "${dayLabel(event.firstDay, today)} au ${dayLabel(event.lastDay, today)}"
            val hours = "${timeLabel(event.startMillis, zone)} à ${timeLabel(event.endMillis, zone)}"
            add("Quand" to if (event.allDay) "$days, toute la journée" else "$days, $hours")
            event.location?.let { add("Lieu" to it) }
        }
    }
}

private fun links(entry: FeedEntry): List<QuickLink> = when (entry) {
    is FeedEntry.Own -> quickLinks(entry.item.title + "\n" + entry.item.details)
    is FeedEntry.Proposal -> listOfNotNull(entry.draft.location?.let(::directions))
    is FeedEntry.Departure -> listOf(directions(entry.plan.label))
    is FeedEntry.Event -> listOfNotNull(entry.event.location?.let(::directions)) + quickLinks(entry.event.description.orEmpty())
    is FeedEntry.Reminder -> quickLinks(entry.card.notes)
}.take(6)

private fun deleteWarning(entry: FeedEntry, children: Int): String? = when (entry) {
    is FeedEntry.Own -> listOfNotNull(
        "Le fichier Obsidian est aussi supprimé.".takeIf { entry.item.docUri != null },
        "Il disparaît aussi chez les autres.".takeIf { entry.item.shared },
        "Ses actions restent dans Cairn.".takeIf { children > 0 },
    ).joinToString(" ").ifEmpty { null }
    is FeedEntry.Departure -> "Ses rappels vocaux sont annulés."
    else -> null
}
