package dev.cairn.agent.domains.items

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
    val sections = todaySections(feed, today, zone).map { it.calmed(today, zone) }
    var open by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = ListPadding) {
        item {
            Text(
                longDayLabel(today),
                Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        sections(sections, today, zone, actions, open) { open = if (it in open) open - it else open + it }
        if (sections.isEmpty()) {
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
