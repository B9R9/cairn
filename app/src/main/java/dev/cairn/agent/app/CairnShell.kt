package dev.cairn.agent.app

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.CalendarEventDraft
import dev.cairn.agent.domains.agenda.DailyScheduleCard
import dev.cairn.agent.domains.agenda.PendingActionsCard
import dev.cairn.agent.domains.capture.CaptureScreen
import dev.cairn.agent.domains.departure.CreateDepartureSheet
import dev.cairn.agent.domains.departure.DepartureCard
import dev.cairn.agent.domains.focus.FocusDashboardCard
import dev.cairn.agent.domains.focus.FocusNotifications
import dev.cairn.agent.domains.focus.FocusSchedule
import dev.cairn.agent.domains.focus.FocusSettingsScreen
import dev.cairn.agent.shared.db.PendingActionStatus
import kotlinx.coroutines.launch

private val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Aujourd'hui", Icons.Filled.Home),
    CAPTURE("Capture", Icons.Filled.Edit),
    SETTINGS("Réglages", Icons.Filled.Settings),
}

@Composable
internal fun CairnShell(refresh: Int, captureRequest: Int, onChanged: () -> Unit) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as CairnApp
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var showDiagnostic by rememberSaveable { mutableStateOf(false) }

    // Tuile rapide : bascule sur la capture à chaque demande.
    LaunchedEffect(captureRequest) {
        if (captureRequest > 0) {
            tab = Tab.CAPTURE
            showDiagnostic = false
        }
    }

    LaunchedEffect(refresh) { FocusSchedule.refreshScreenTime(ctx) }

    var creatingDeparture by rememberSaveable { mutableStateOf(false) }

    fun toast(message: String) = Toast.makeText(ctx, message, Toast.LENGTH_LONG).show()

    fun confirmEvent(actionId: Long, draft: CalendarEventDraft) {
        scope.launch { app.confirmCalendarEvent.confirm(actionId, draft)?.let(::toast) }
    }

    /** Événement validé avant que l'accès à l'agenda soit accordé. */
    var awaitingPermission by remember { mutableStateOf<Pair<Long, CalendarEventDraft>?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val event = awaitingPermission
        awaitingPermission = null
        if (granted.isEmpty() || granted.values.any { !it }) {
            toast("Accès à l'agenda refusé : l'événement reste à valider.")
        } else if (event != null) {
            confirmEvent(event.first, event.second)
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry; showDiagnostic = false },
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(entry.label) },
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            when {
                tab == Tab.TODAY -> TabScreen("Cairn") {
                    DailyScheduleCard(database = app.database)
                    DepartureCard(
                        database = app.database,
                        onCancel = { plan -> scope.launch { app.departures.cancel(plan) } },
                        onCheck = { id, item, checked ->
                            scope.launch { app.departures.setChecked(id, item, checked) }
                        },
                    )
                    OutlinedButton(onClick = { creatingDeparture = !creatingDeparture }) {
                        Text(if (creatingDeparture) "Fermer" else "Nouveau départ")
                    }
                    if (creatingDeparture) {
                        CreateDepartureSheet(app.parseDeparture, onCreate = { plan ->
                            creatingDeparture = false
                            scope.launch {
                                app.departures.create(plan)
                                if (!app.departures.remindersAreExact) {
                                    toast("Rappels approximatifs : autorise les alarmes exactes dans Diagnostic système.")
                                }
                            }
                        })
                    }
                    FocusDashboardCard(
                        database = app.database,
                        onReadDigestNow = {
                            if (FocusNotifications.canShow(ctx)) FocusSchedule.digestNow(ctx)
                            else toast("Autorise les notifications de Cairn pour lire le digest.")
                        },
                    )
                    PendingActionsCard(
                        database = app.database,
                        onValidateCalendar = { action, draft ->
                            val hasPermission = CALENDAR_PERMISSIONS.all {
                                ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
                            }
                            if (hasPermission) {
                                confirmEvent(action.id, draft)
                            } else {
                                awaitingPermission = action.id to draft
                                permissionLauncher.launch(CALENDAR_PERMISSIONS)
                            }
                        },
                        onIgnore = { action ->
                            scope.launch {
                                app.database.pendingActionDao()
                                    .updateStatus(action.id, PendingActionStatus.REJECTED)
                            }
                        },
                    )
                }
                tab == Tab.CAPTURE -> CaptureScreen(
                    app.captureNote, app.indexVault, app.database.vaultFtsDao(), app.vault, { Checks.vaultName(ctx) }, refresh,
                    orchestrator = app.orchestrator,
                )
                showDiagnostic -> {
                    androidx.activity.compose.BackHandler { showDiagnostic = false }
                    // key(refresh) force une relecture de tous les états au retour dans l'app.
                    key(refresh) { DiagnosticScreen(onChanged) }
                }
                else -> TabScreen("Réglages") {
                    ListItem(
                        headlineContent = { Text("Diagnostic système") },
                        supportingContent = { Text("Permissions, alarme, vault, notifications, temps d'écran") },
                        modifier = Modifier.clickable { showDiagnostic = true },
                    )
                    FocusSettingsScreen(app.database)
                }
            }
        }
    }
}

@Composable
private fun TabScreen(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}
