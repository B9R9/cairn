package dev.cairn.agent.domains.items

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneId

/** Ce que les listes peuvent déclencher. */
internal class FeedActions(
    val open: (FeedEntry) -> Unit,
    val setDone: (ItemEntity, Boolean) -> Unit,
    val validate: (FeedEntry.Proposal) -> Unit,
)

/** Seul ce qui attend une réponse est compté : un total de tâches ne ferait que peser. */
private val COUNTED = setOf("On t'attend", "À revoir", "À valider")

/** [open] : titres des sections dépliées. */
internal fun LazyListScope.sections(
    sections: List<Section>, today: LocalDate, zone: ZoneId, actions: FeedActions,
    open: List<String> = emptyList(), onOpen: (String) -> Unit = {},
) {
    sections.forEach { section ->
        item(key = "section:${section.title}") { SectionTitle(section.title, section.entries.size.takeIf { section.title in COUNTED }) }
        items(section.entries, key = { it.key }) { FeedRow(it, today, zone, actions) }
        if (section.waiting.isNotEmpty()) {
            val isOpen = section.title in open
            if (isOpen) items(section.waiting, key = { it.key }) { FeedRow(it, today, zone, actions) }
            item(key = "waiting:${section.title}") {
                TextButton({ onOpen(section.title) }, Modifier.padding(horizontal = 16.dp)) { Text(if (isOpen) "Replier" else "Peut attendre") }
            }
        }
    }
}

@Composable
internal fun SectionTitle(title: String, count: Int? = null) {
    Text(
        if (count == null) title else "$title · $count",
        Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Une ligne : description courte, date ou contexte, et l'action la plus utile à portée de pouce. */
@Composable
internal fun FeedRow(entry: FeedEntry, today: LocalDate, zone: ZoneId, actions: FeedActions) {
    val context = LocalContext.current
    val own = (entry as? FeedEntry.Own)?.item
    val done = own?.done == true
    Row(
        Modifier.fillMaxWidth().clickable { actions.open(entry) }.heightIn(min = 60.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (own?.kind == ItemKind.ACTION) {
            Box(Modifier.size(56.dp), Alignment.Center) {
                Checkbox(
                    done, { actions.setDone(own, it) },
                    Modifier.semantics { contentDescription = "Fait : ${entry.title}" },
                )
            }
        } else {
            Box(Modifier.size(56.dp), Alignment.Center) {
                Text(
                    marker(entry, zone),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Column(Modifier.weight(1f).padding(top = 10.dp, bottom = 10.dp, end = 8.dp), Arrangement.spacedBy(2.dp)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            val facts = facts(entry, today, zone)
            if (facts.isNotEmpty()) {
                Text(
                    facts,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when (entry) {
            is FeedEntry.Proposal -> TextButton({ actions.validate(entry) }) { Text("Valider") }
            is FeedEntry.Event -> entry.event.location?.let { place ->
                TextButton({ context.open(directions(place)) }) { Text("Itinéraire") }
            }
            is FeedEntry.Departure -> TextButton({ context.open(directions(entry.plan.label)) }) { Text("Itinéraire") }
            is FeedEntry.Own -> if (entry.awaitsMe) {
                TextButton({ actions.open(entry) }) { Text("Répondre") }
            } else if (entry.openActions > 0) {
                TextButton({ actions.open(entry) }) {
                    Text(if (entry.openActions == 1) "1 action" else "${entry.openActions} actions")
                }
            }
        }
    }
}

/** L'heure quand elle existe, sinon la nature de l'entrée : la colonne de gauche se lit comme un horaire. */
private fun marker(entry: FeedEntry, zone: ZoneId): String = when {
    entry.at != null && entry.hasTime -> timeLabel(entry.at!!, zone)
    entry is FeedEntry.Event -> "Jour"
    else -> "Note"
}

private fun facts(entry: FeedEntry, today: LocalDate, zone: ZoneId): String = buildList {
    if (entry.importance == Importance.HIGH) add("Important")
    when (entry) {
        is FeedEntry.Own -> {
            entry.item.dueAt?.let { add(whenLabel(it, entry.item.dueHasTime, today, zone)) }
            Repeat.parse(entry.item.repeat)?.let { add(it.label()) }
            addAll(entry.sharingLabels)
            entry.item.details.lineSequence().firstOrNull { it.isNotBlank() }?.let { add(it.trim()) }
            if (isEmpty() && entry.item.kind == ItemKind.NOTE) add(whenLabel(entry.createdAt, true, today, zone))
        }
        is FeedEntry.Proposal -> {
            add(whenLabel(entry.at, true, today, zone))
            Repeat.parse(entry.draft.repeat)?.let { add(it.label()) }
            entry.draft.location?.let { add(it) }
        }
        is FeedEntry.Departure -> add("Départ · " + dayLabel(entry.at.toDay(zone), today))
        is FeedEntry.Event -> {
            if (!entry.event.allDay) {
                add(durationLabel((entry.event.endMillis - entry.event.startMillis) / 60_000))
            }
            entry.event.location?.let { add(it) }
        }
    }
}.joinToString(" · ")
