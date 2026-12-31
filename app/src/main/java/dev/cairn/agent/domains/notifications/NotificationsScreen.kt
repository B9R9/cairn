package dev.cairn.agent.domains.notifications

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.apps.AppBanner
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.SectionTitle
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.modules.moduleOf
import dev.cairn.agent.domains.modules.shortDay
import dev.cairn.agent.domains.modules.upcoming
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Au-delà, une liste est repliée : elle ne doit pas peser. */
private const val VISIBLE = 4

/** Le centre de notifications : les rappels que Cairn va envoyer, ceux qu'il a envoyés, et lesquels accepter. */
@Composable
internal fun NotificationsScreen(manage: ManageNotifications, cards: List<Card>, apps: Set<MiniApp>, now: LocalDateTime, allowed: Boolean, onAllow: () -> Unit, onOpen: (MiniApp, Long) -> Unit) {
    val rules by manage.rules.collectAsState()
    val context = LocalContext.current
    val next = remember(cards, rules, now.withSecond(0).withNano(0)) { upcoming(cards, now, rules) }
    var unfolded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    /** L'heure en cours de réglage : « de » ou « à ». */
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { AppBanner(MiniApp.NOTIFICATIONS) }
        if (!allowed) item {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(8.dp)) {
                Text("Android ne laisse pas Cairn t'envoyer de notifications.", style = MaterialTheme.typography.bodyLarge)
                Button(onAllow) { Text("Autoriser") }
            }
        }
        item { SectionTitle("À venir") }
        if (next.isEmpty()) item { Quiet("Aucun rappel prévu. Une fiche avec une date en crée un.") }
        folded("next", next, unfolded, { unfolded = it }) { (at, card) ->
            val app = moduleOf(card)!!.app
            Line(card.title, "${whenText(at, now.toLocalDate())} · ${app.label}") { onOpen(app, card.id) }
        }
        item { SectionTitle("Reçues") }
        if (rules.received.isEmpty()) item { Quiet("Rien reçu pour l'instant.") }
        folded("past", rules.received, unfolded, { unfolded = it }) { one ->
            Line(one.title, "${whenText(one.at, now.toLocalDate())} · ${one.app.label}") { onOpen(one.app, one.card) }
        }
        if (rules.received.isNotEmpty()) item { TextButton(manage::clear, Modifier.padding(horizontal = 8.dp)) { Text("Effacer la liste") } }

        item { SectionTitle("Heures calmes") }
        item { Toggle("Ne pas me déranger", "Les rappels attendent la fin. Les médicaments gardent leur heure.", rules.quiet, manage::quiet) }
        if (rules.quiet) item {
            Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ picking = "de" }) { Text("De ${clock(rules.from)}") }
                OutlinedButton({ picking = "à" }) { Text("À ${clock(rules.until)}") }
            }
        }

        item { SectionTitle("Par app") }
        val mine = MiniApp.CATALOGUE.filter { it in apps }
        if (mine.isEmpty()) item { Quiet("Ajoute des apps pour choisir lesquelles peuvent te prévenir.") }
        items(mine, key = { it.name }) { app -> Toggle(app.label, null, rules.rings(app)) { manage.ring(app, it) } }
        item {
            TextButton({ context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }, Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                Text("Départs, son et vibration : réglages Android")
            }
        }
    }
    picking?.let { which ->
        TimeDialog(if (which == "de") rules.from else rules.until, { picking = null }) { time ->
            picking = null
            if (which == "de") manage.hours(time, rules.until) else manage.hours(rules.from, time)
        }
    }
}

private fun <T> LazyListScope.folded(key: String, all: List<T>, open: List<String>, onChange: (List<String>) -> Unit, row: @Composable (T) -> Unit) {
    val isOpen = key in open
    items(if (isOpen) all else all.take(VISIBLE)) { row(it) }
    if (all.size > VISIBLE) item { TextButton({ onChange(if (isOpen) open - key else open + key) }, Modifier.padding(horizontal = 8.dp)) { Text(if (isOpen) "Replier" else "Voir tout") } }
}

private fun clock(time: LocalTime) = "%02d:%02d".format(time.hour, time.minute)
private fun whenText(at: LocalDateTime, today: LocalDate) = "${shortDay(at.toLocalDate(), today).capitalized()}, ${clock(at.toLocalTime())}"

@Composable
private fun Quiet(text: String) = Text(text, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Line(title: String, below: String, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(below, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Toggle(title: String, below: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (below != null) Text(below, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onClose: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onClose, confirmButton = { TextButton({ onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClose) { Text("Annuler") } }, text = { TimePicker(state) },
    )
}
