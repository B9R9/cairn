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
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import dev.cairn.agent.shared.ui.byNight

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
    HOME("Maison", "Les lumières, les volets et le chauffage, en démonstration", BULB_ICON, 3, scene(0xFFC9E6E4, 0xFFFFF6DC, 0xFF9CCBC4, 0xFF5F9C9A, 0xFF1F4E5A));

    val color: Color get() = PEBBLE_COLORS.getOrElse(pebble) { Color(0xFFA9DDB0) }
}

private val BULB_ICON = materialIcon("Cairn.Bulb") {
    materialPath {
        moveTo(12f, 2f)
        curveTo(8.1f, 2f, 5f, 5.1f, 5f, 9f)
        curveTo(5f, 11.4f, 6.2f, 13.5f, 8f, 14.7f)
        lineTo(8f, 18f); lineTo(16f, 18f); lineTo(16f, 14.7f)
        curveTo(17.8f, 13.5f, 19f, 11.4f, 19f, 9f)
        curveTo(19f, 5.1f, 15.9f, 2f, 12f, 2f)
        close()
        moveTo(9f, 19.5f); lineTo(15f, 19.5f); lineTo(15f, 21.5f); lineTo(9f, 21.5f); close()
    }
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
        Modifier.padding(start = (30 - 10 * app.pebble).dp, end = (48 - 16 * app.pebble).dp).fillMaxWidth()
            .clip(PebbleShape(app.pebble)).background(app.color).clickable(onClick = onOpen)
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
    val colors = if (night) app.scene.map { it.byNight() } else app.scene
    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).clickable(onClick = onOpen).heightIn(min = 168.dp),
    ) {
        RidgeTile(colors, app.pebble.toFloat(), night, Modifier.matchParentSize())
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
