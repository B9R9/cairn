package dev.cairn.agent.app

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.DailyScheduleCard
import dev.cairn.agent.domains.agenda.PendingActionsCard
import dev.cairn.agent.domains.capture.CaptureScreen
import dev.cairn.agent.domains.focus.FocusDashboardCard
import dev.cairn.agent.domains.focus.FocusSettingsScreen
import dev.cairn.agent.shared.db.PendingActionStatus
import kotlinx.coroutines.launch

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

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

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
                    FocusDashboardCard(
                        database = app.database,
                        onReadDigestNow = {
                            scope.launch {
                                val workManager = androidx.work.WorkManager.getInstance(ctx)
                                workManager.enqueueUniqueWork(
                                    dev.cairn.agent.domains.focus.DigestWorker.WORK_NAME,
                                    androidx.work.ExistingWorkPolicy.REPLACE,
                                    androidx.work.OneTimeWorkRequestBuilder<
                                        dev.cairn.agent.domains.focus.DigestWorker
                                        >().build(),
                                )
                            }
                        },
                    )
                    PendingActionsCard(
                        database = app.database,
                        onValidateCalendar = { action, draft ->
                            val hasPermission = ContextCompat.checkSelfPermission(
                                ctx, Manifest.permission.WRITE_CALENDAR
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPermission) {
                                scope.launch {
                                    app.calendarWriter.insertEvent(draft)
                                    app.database.pendingActionDao()
                                        .updateStatus(action.id, PendingActionStatus.CONFIRMED)
                                }
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_CALENDAR,
                                        Manifest.permission.WRITE_CALENDAR,
                                    )
                                )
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
                    FocusSettingsScreen()
                    dev.cairn.agent.shared.llm.LlmSettingsScreen(
                        lifecycle = app.llmLifecycle,
                    )
                    dev.cairn.agent.shared.llm.LlmChatScreen(
                        llmEngine = app.llmEngine,
                    )
                }
            }
        }
    }
}

@Composable
private fun TabScreen(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}
