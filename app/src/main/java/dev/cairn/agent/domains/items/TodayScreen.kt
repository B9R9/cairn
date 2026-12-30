package dev.cairn.agent.domains.items

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.LocalNow
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.LookHeader
import dev.cairn.agent.shared.ui.PEBBLE_COLORS
import dev.cairn.agent.shared.ui.PebbleShape
import java.time.LocalDate
import java.time.ZoneId

/** Laisse le dernier élément visible au-dessus du bouton +. */
internal val ListPadding = PaddingValues(bottom = 96.dp)

/** Récap de la journée. [footer] : cartes des autres domaines. */
@Composable
internal fun TodayScreen(
    feed: List<FeedEntry>,
    today: LocalDate,
    zone: ZoneId,
    state: LazyListState,
    calendarAllowed: Boolean,
    onAllowCalendar: () -> Unit,
    actions: FeedActions,
    footer: @Composable () -> Unit,
) {
    val all = todaySections(feed, today, zone)
    val next = nextOf(all, LocalNow.current.toEpochMilli())
    val sections = all.without(next).map { it.calmed(today, zone) }
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = ListPadding) {
        item {
            // Le jour seul sur sa ligne : « Mercredi », puis « 30 décembre ».
            LookHeader(longDayLabel(today).replaceFirst(' ', '\n'), 120.dp) { next?.let { Next(it, zone, actions) } }
        }
        sections(sections, today, zone, actions, open) { open = if (it in open) open - it else open + it }
        if (sections.isEmpty() && next == null) {
            item {
                Text(
                    "Rien pour aujourd'hui. Le bouton + ajoute une note, une action ou un rendez-vous.",
                    Modifier.padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!calendarAllowed) item { CalendarAccess(onAllowCalendar) }
        item { footer() }
    }
}

/** La prochaine chose de la journée, en grand. */
@Composable
private fun Next(entry: FeedEntry, zone: ZoneId, actions: FeedActions) {
    val context = LocalContext.current
    val pebbles = LocalLook.current == Look.PEBBLES
    val ground = when {
        pebbles -> MaterialTheme.colorScheme.primary
        LocalSky.current.night -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val place = when (entry) {
        is FeedEntry.Departure -> entry.plan.label
        is FeedEntry.Event -> entry.event.location
        else -> null
    }
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        if (pebbles) PebbleShape(2) else MaterialTheme.shapes.large, ground, Color.White,
    ) {
        Column(
            Modifier.clickable { actions.open(entry) }.padding(horizontal = if (pebbles) 28.dp else 20.dp, vertical = 18.dp),
        ) {
            Text("Ensuite, à ${timeLabel(entry.at!!, zone)}", style = MaterialTheme.typography.labelLarge)
            Text(
                if (entry is FeedEntry.Departure) "Départ : ${entry.title}" else entry.title,
                style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (place != null) Button(
                { context.open(directions(place)) }, Modifier.padding(top = 10.dp),
                colors = ButtonDefaults.buttonColors(if (pebbles) PEBBLE_COLORS[2] else Color(0xFFFFC3A6), if (pebbles) ground else Color(0xFF3A1B45)),
            ) { Text("Itinéraire") }
        }
    }
}

@Composable
internal fun CalendarAccess(onAllow: () -> Unit) {
    Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Les rendez-vous de ton agenda peuvent s'afficher ici.",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onAllow) { Text("Autoriser") }
    }
}
