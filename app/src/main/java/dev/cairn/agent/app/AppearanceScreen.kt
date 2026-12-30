package dev.cairn.agent.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.cairn.agent.shared.ui.DawnScene
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.PebblePile

/** Le choix du thème, appliqué tout de suite. */
@Composable
internal fun AppearanceScreen(current: Look, onChoose: (Look) -> Unit, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
            Text("Apparence", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(16.dp)) {
            Look.entries.forEach { look ->
                Surface(
                    Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(Modifier.selectable(look == current, role = Role.RadioButton) { onChoose(look) }) {
                        when (look) {
                            Look.DAWN -> DawnScene(
                                LocalSky.current, MaterialTheme.colorScheme.surfaceContainer, 130.dp, Modifier.fillMaxWidth().height(170.dp),
                            )
                            Look.PEBBLES -> Box(Modifier.fillMaxWidth().background(Color(0xFFF4F5EF)).padding(vertical = 30.dp)) {
                                PebblePile(Modifier.fillMaxWidth().height(110.dp))
                            }
                        }
                        Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            RadioButton(look == current, onClick = null)
                            Column(Modifier.weight(1f)) {
                                Text(look.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    look.description, style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
