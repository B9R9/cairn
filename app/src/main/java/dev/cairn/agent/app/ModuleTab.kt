package dev.cairn.agent.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.domains.items.toDay
import dev.cairn.agent.domains.modules.ModuleActions
import dev.cairn.agent.domains.modules.ModuleAlarms
import dev.cairn.agent.domains.modules.ModuleScreen
import dev.cairn.agent.domains.modules.ModuleState
import dev.cairn.agent.domains.modules.ModuleView
import dev.cairn.agent.domains.modules.module
import dev.cairn.agent.domains.modules.moduleOf
import dev.cairn.agent.domains.notifications.NotificationsScreen
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val EVENING = 18

/** Les soirs où quelque chose est déjà prévu. */
internal fun busyEvenings(feed: List<FeedEntry>, zone: ZoneId): Set<LocalDate> = feed
    .filter { it.hasTime && it !is FeedEntry.Own && Instant.ofEpochMilli(it.at!!).atZone(zone).hour >= EVENING }.map { it.at!!.toDay(zone) }.toSet()

/** Une ligne par app du catalogue : ce qu'elle a de plus utile à dire. Rien tant qu'elle est vide. */
internal fun moduleNews(state: ModuleState, view: ModuleView): Map<MiniApp, String> = state.modules
    .filter { module -> view.cards.any { moduleOf(it) == module } }
    .mapNotNull { module -> module.highlights(view).firstOrNull()?.let { module.app to listOfNotNull(it.title, it.lines.firstOrNull()).joinToString(" : ") } }.toMap()

/** Une app du catalogue ouverte. */
@Composable
internal fun ModuleTab(
    app: CairnApp, open: MiniApp, view: ModuleView, openCard: Long?, onOpenCard: (Long?) -> Unit, onNext: () -> Unit, actions: ModuleActions,
) {
    val module = open.module ?: return
    val context = LocalContext.current
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { app.cardPhotos.purge(app.modules.state.value.cards.mapNotNull { it.photo }.toSet()) } }
    var allowed by remember { mutableStateOf(ModuleAlarms.allowed(context)) }
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    // Seulement quand une fiche de cette app doit prévenir.
    val rings = view.cards.any { card -> moduleOf(card) == module && !card.done && (card.due != null || card["heures"].isNotEmpty()) }
    Column {
        if (rings && !allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Cairn peut te prévenir à temps.", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ asking.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Autoriser") }
            }
        }
        ModuleScreen(module, view, app.modules, app.cardPhotos, app.receipts::rows, openCard, onOpenCard, onNext, actions)
    }
}

/** Le centre de notifications, avec l'autorisation d'Android. */
@Composable
internal fun NoticesTab(app: CairnApp, state: ModuleState, now: LocalDateTime, /** Change à chaque retour dans l'app. */ refresh: Int, onOpen: (MiniApp, Long?) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(ModuleAlarms.allowed(context)) }
    val asking = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        // Déjà refusée deux fois, Android ne demande plus : seul son écran de réglages le permet.
        if (!it) context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
    // Au retour des réglages Android.
    LaunchedEffect(refresh) { allowed = ModuleAlarms.allowed(context) }
    NotificationsScreen(app.notices, state.active, state.apps, now, allowed, {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) asking.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }) { target, card -> onOpen(target, card.takeIf { id -> state.cards.any { it.id == id } }) }
}
