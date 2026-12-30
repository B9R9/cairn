package dev.cairn.agent.domains.apps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.EntryKind

/** Les apps de Cairn. Le chat leur confie les demandes, et chacune s'utilise aussi seule. */
internal enum class MiniApp(val label: String, val description: String, val icon: ImageVector) {
    NOTES("Notes", "Tes notes et tes actions, avec la recherche Obsidian", Icons.AutoMirrored.Filled.List),
    AGENDA("Agenda", "Tes rendez-vous, tes départs et tes échéances", Icons.Filled.DateRange),
    KITCHEN("Coursy", "Les repas, la liste de courses et le placard", Icons.Filled.ShoppingCart),
}

/** L'app qui reçoit ce type d'entrée. */
internal val EntryKind.app: MiniApp
    get() = when (this) {
        EntryKind.NOTE, EntryKind.ACTION -> MiniApp.NOTES
        EntryKind.EVENT, EntryKind.DEPARTURE -> MiniApp.AGENDA
        EntryKind.SHOPPING, EntryKind.MEAL, EntryKind.PANTRY -> MiniApp.KITCHEN
    }

@Composable
internal fun AppsScreen(onOpen: (MiniApp) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(12.dp),
    ) {
        Text("Apps", style = MaterialTheme.typography.headlineSmall)
        MiniApp.entries.forEach { app ->
            Card({ onOpen(app) }, Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Icon(app.icon, null, tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            app.description, style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** Une app ouverte, avec le retour vers la liste. */
@Composable
internal fun OpenApp(app: MiniApp, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Toutes les apps") }
            Text(app.label, style = MaterialTheme.typography.titleLarge)
        }
        content()
    }
}
