package dev.cairn.agent.domains.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Les appareils, pièce par pièce. */
@Composable
internal fun HomeScreen(home: ManageHome) {
    val devices by home.devices.collectAsState()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text(
                "Maison de démonstration : aucun appareil réel n'est branché. Essaie aussi dans le chat « éteins la lumière du salon ».",
                Modifier.padding(bottom = 12.dp), color = quiet,
            )
            val running = devices.filter { it.on && (it.kind == DeviceKind.LIGHT || it.kind == DeviceKind.PLUG) }
            Button({ home.change(running.map { it.id }.toSet(), HomeChange.Switch(false)) }, enabled = running.isNotEmpty()) { Text("Tout éteindre") }
        }
        items(devices.groupBy { it.room }.toList(), key = { it.first }) { (room, inside) ->
            Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(8.dp)) {
                    Text(room, style = MaterialTheme.typography.titleLarge)
                    inside.forEach { device -> DeviceRow(device) { home.change(setOf(device.id), it) } }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(device: Device, onChange: (HomeChange) -> Unit) {
    val label = "${device.name}, ${device.room}"
    Column {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(device.name, style = MaterialTheme.typography.titleMedium)
                Text(device.state(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (device.kind == DeviceKind.HEATING && device.on) {
                FilledTonalButton({ onChange(HomeChange.Step(-0.5)) }, Modifier.semantics { contentDescription = "Baisser : $label" }) { Text("−") }
                FilledTonalButton({ onChange(HomeChange.Step(0.5)) }, Modifier.semantics { contentDescription = "Monter : $label" }) { Text("+") }
            }
            Switch(device.on, { onChange(HomeChange.Switch(it)) }, Modifier.semantics { contentDescription = label })
        }
        if (device.kind == DeviceKind.SHUTTER || (device.kind == DeviceKind.LIGHT && device.on)) {
            // L'appareil ne change qu'une fois le doigt levé.
            var at by remember(device) { mutableStateOf(device.level.toFloat()) }
            Slider(
                at, { at = it }, Modifier.semantics { contentDescription = "Réglage : $label" }, valueRange = 0f..100f,
                onValueChangeFinished = { onChange(HomeChange.Level((at / 5).roundToInt() * 5.0)) },
            )
        }
    }
}
