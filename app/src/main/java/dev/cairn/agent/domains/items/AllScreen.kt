package dev.cairn.agent.domains.items

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.db.VaultFtsEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Vue calendrier de l'onglet Tout ; [shown] faux : vue liste. */
internal data class CalendarView(
    val shown: Boolean,
    val month: YearMonth,
    val day: LocalDate,
    val allowed: Boolean,
    val show: (Boolean) -> Unit,
    val onMonth: (YearMonth) -> Unit,
    val onDay: (LocalDate) -> Unit,
    val onAllow: () -> Unit,
)

/** Toutes les notes et actions, en liste ou en calendrier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AllScreen(
    feed: List<FeedEntry>,
    today: LocalDate,
    zone: ZoneId,
    state: LazyListState,
    calendar: CalendarView,
    vaultProblem: String?,
    searchVault: suspend (String) -> List<VaultFtsEntity>,
    openVaultNote: (VaultFtsEntity) -> Unit,
    actions: FeedActions,
) {
    Column(Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp)) {
            listOf("Liste", "Calendrier").forEachIndexed { index, label ->
                val showsCalendar = index == 1
                SegmentedButton(
                    calendar.shown == showsCalendar, { calendar.show(showsCalendar) }, SegmentedButtonDefaults.itemShape(index, 2),
                ) { Text(label) }
            }
        }
        if (calendar.shown) CalendarContent(feed, today, zone, calendar, actions)
        else ListContent(feed, today, zone, state, vaultProblem, searchVault, openVaultNote, actions)
    }
}

@Composable
private fun ListContent(
    feed: List<FeedEntry>,
    today: LocalDate,
    zone: ZoneId,
    state: LazyListState,
    vaultProblem: String?,
    searchVault: suspend (String) -> List<VaultFtsEntity>,
    openVaultNote: (VaultFtsEntity) -> Unit,
    actions: FeedActions,
) {
    var filter by rememberSaveable { mutableStateOf(FeedFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(FeedSort.DATE) }
    var query by rememberSaveable { mutableStateOf("") }
    var vaultNotes by remember { mutableStateOf(emptyList<VaultFtsEntity>()) }
    LaunchedEffect(query, feed) {
        val linked = feed.mapNotNull { (it as? FeedEntry.Own)?.item?.docUri }.toSet()
        vaultNotes = if (query.isBlank()) emptyList() else searchVault(query).filter { it.docUri !in linked }
    }
    val found = if (query.isBlank()) feed else feed.filter { matches(it, query) }
    val sections = allSections(found, filter, sort, today, zone)

    LazyColumn(Modifier.fillMaxSize(), state, contentPadding = ListPadding) {
        item {
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Chercher dans Cairn et Obsidian") }, singleLine = true,
            )
        }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                FeedFilter.entries.forEach { FilterChip(filter == it, { filter = it }, { Text(it.label) }) }
            }
        }
        item {
            Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Trier par", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FeedSort.entries.forEach { option ->
                    TextButton({ sort = option }) {
                        Text(
                            option.label.lowercase(),
                            color = if (sort == option) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        vaultProblem?.let { message ->
            item {
                Text(
                    message, Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        sections(sections, today, zone, actions)
        if (vaultNotes.isNotEmpty()) {
            item { SectionTitle("Autres notes Obsidian", vaultNotes.size) }
            items(vaultNotes, key = { it.docUri }) { note ->
                ListItem(
                    headlineContent = { Text(note.title) },
                    supportingContent = { Text(note.body.take(200), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.clickable { openVaultNote(note) },
                )
            }
        }
        if (sections.isEmpty() && vaultNotes.isEmpty()) {
            item {
                Text(
                    if (query.isBlank()) "Rien ici pour l'instant." else "Aucun résultat pour « ${query.trim()} ».",
                    Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CalendarContent(
    feed: List<FeedEntry>, today: LocalDate, zone: ZoneId, calendar: CalendarView, actions: FeedActions,
) {
    val counts = remember(feed, calendar.month) {
        monthDays(calendar.month).associateWith { dayEntries(feed, it, zone).size }
    }
    val entries = dayEntries(feed, calendar.day, zone)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding) {
        item {
            CalendarMonth(calendar.month, calendar.day, today, { counts[it] ?: 0 }, calendar.onMonth, calendar.onDay)
        }
        if (!calendar.allowed) item { CalendarAccess(calendar.onAllow) }
        item { SectionTitle(longDayLabel(calendar.day)) }
        items(entries, key = { it.key }) { FeedRow(it, today, zone, actions) }
        if (entries.isEmpty()) {
            item { Text("Rien ce jour-là.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
