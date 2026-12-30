package dev.cairn.agent.domains.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.LocalSky
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.PEBBLE_COLORS
import dev.cairn.agent.shared.ui.PebbleShape
import dev.cairn.agent.shared.ui.RidgeTile

/** Les apps de Cairn. Le chat leur confie les demandes, et chacune s'utilise aussi seule. */
internal enum class MiniApp(
    val label: String, val description: String, val icon: ImageVector,
    /** Sa couleur dans le thème Galets. */
    val pebble: Int,
    /** Son paysage dans le thème Aube : ciel, soleil, puis trois reliefs. */
    val scene: List<Color>,
) {
    NOTES("Notes", "Tes notes et tes actions, avec la recherche Obsidian", Icons.AutoMirrored.Filled.List, 0, scene(0xFFFFE0B8, 0xFFFFF9E8, 0xFFFFBE94, 0xFFF08F7F, 0xFF8F3F62)),
    AGENDA("Agenda", "Tes rendez-vous, tes départs et tes échéances", Icons.Filled.DateRange, 1, scene(0xFFFFC9CF, 0xFFFFF0E2, 0xFFEE9DB4, 0xFFC06A9A, 0xFF5E2F70)),
    KITCHEN("Coursy", "Les repas, la liste de courses et le placard", Icons.Filled.ShoppingCart, 2, scene(0xFFD9D3F7, 0xFFFFF6DF, 0xFFB3A5E8, 0xFF8272C4, 0xFF3F3482)),
}

private fun scene(vararg colors: Long) = colors.map { Color(it) }

/** L'app qui reçoit ce type d'entrée. */
internal val EntryKind.app: MiniApp
    get() = when (this) {
        EntryKind.NOTE, EntryKind.ACTION -> MiniApp.NOTES
        EntryKind.EVENT, EntryKind.DEPARTURE -> MiniApp.AGENDA
        EntryKind.SHOPPING, EntryKind.MEAL, EntryKind.PANTRY -> MiniApp.KITCHEN
    }

/** [news] : la dernière nouvelle de chaque app, à la place de sa description. */
@Composable
internal fun AppsScreen(news: Map<MiniApp, String>, onOpen: (MiniApp) -> Unit) {
    val pebbles = LocalLook.current == Look.PEBBLES
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(if (pebbles) 6.dp else 14.dp),
    ) {
        Text("Apps", Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineLarge)
        MiniApp.entries.forEach { app ->
            val line = news[app] ?: app.description
            if (pebbles) PebbleApp(app, line) { onOpen(app) } else SceneApp(app, line) { onOpen(app) }
        }
    }
}

@Composable
private fun PebbleApp(app: MiniApp, line: String, onOpen: () -> Unit) {
    Column(
        // La pile s'élargit vers le bas.
        Modifier.padding(start = (24 - 12 * app.pebble).dp, end = (40 - 20 * app.pebble).dp).fillMaxWidth()
            .clip(PebbleShape(app.pebble)).background(PEBBLE_COLORS[app.pebble]).clickable(onClick = onOpen)
            .heightIn(min = 160.dp).padding(horizontal = 34.dp, vertical = 22.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        Icon(app.icon, null, Modifier.size(30.dp))
        Text(app.label, style = MaterialTheme.typography.headlineLarge)
        Text(line, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SceneApp(app: MiniApp, line: String, onOpen: () -> Unit) {
    val night = LocalSky.current.night
    // La nuit, le même paysage s'assombrit. Le premier plan est déjà foncé.
    val colors = if (night) app.scene.map { lerp(it, Color(0xFF16122F), 0.62f) } else app.scene
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).clickable(onClick = onOpen).heightIn(min = 168.dp),
    ) {
        RidgeTile(colors, app.pebble.toFloat(), Modifier.matchParentSize())
        Row(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(app.icon, null, Modifier.size(28.dp))
            Text(app.label, style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            line, Modifier.align(Alignment.BottomStart).fillMaxWidth().background(colors.last()).padding(start = 20.dp, end = 20.dp, bottom = 14.dp),
            color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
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
