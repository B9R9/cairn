package dev.cairn.agent.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

private enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Aujourd'hui", Icons.Filled.Home),
    CAPTURE("Capture", Icons.Filled.Edit),
    SETTINGS("Réglages", Icons.Filled.Settings),
}

@Composable
internal fun CairnShell(refresh: Int, onChanged: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var showDiagnostic by rememberSaveable { mutableStateOf(false) }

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
                tab == Tab.TODAY -> TabScreen("Cairn") { Text("Rien à valider pour l'instant.") }
                tab == Tab.CAPTURE -> TabScreen("Capture") { Text("La capture rapide arrive au prochain cycle.") }
                showDiagnostic -> {
                    BackHandler { showDiagnostic = false }
                    // key(refresh) force une relecture de tous les états au retour dans l'app.
                    key(refresh) { DiagnosticScreen(onChanged) }
                }
                else -> TabScreen("Réglages") {
                    ListItem(
                        headlineContent = { Text("Diagnostic système") },
                        supportingContent = { Text("Permissions, alarme, vault, notifications, temps d'écran") },
                        modifier = Modifier.clickable { showDiagnostic = true },
                    )
                }
            }
        }
    }
}

@Composable
private fun TabScreen(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}
