package dev.cairn.agent.domains.apps

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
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
    HOME("Maison", "Les lumières, les volets et le chauffage, en démonstration", BULB_ICON, 3, scene(0xFFC9E6E4, 0xFFFFF6DC, 0xFF9CCBC4, 0xFF5F9C9A, 0xFF1F4E5A)),
    NOTIFICATIONS("Notifications", "Les rappels à venir et reçus, lesquels accepter, et tes heures calmes", Icons.Filled.Notifications, 0, hues(215f)),

    // Le catalogue : chacune s'active à part, et le chat ne lui confie rien avant.
    PEOPLE("Carnet", "Les proches, leurs anniversaires, leurs numéros, les adresses et les poubelles", Icons.Filled.Person, 0, hues(28f)),
    PAPERS("Papiers et entretien", "Garanties, contrats, factures, voiture et chaudière, avec un rappel avant chaque échéance", ModuleIcons.Paper, 1, hues(205f)),
    SCHOOL("École et enfants", "Le mot de la maîtresse, les activités, les tailles et l'argent de poche", ModuleIcons.School, 2, hues(45f)),
    HOUSEHOLD("Foyer", "Les corvées chacun son tour, les dépenses partagées et le budget", Icons.Filled.Home, 0, hues(150f)),
    COUPLE("À deux", "Idées de cadeaux, soirées à deux et dates qui comptent", Icons.Filled.Favorite, 1, hues(345f)),
    CUSTODY("Garde alternée", "Qui a les enfants, les échanges, les frais et le sac", ModuleIcons.Swap, 2, hues(185f)),
    HEALTH("Santé de la famille", "Médicaments à l'heure, vaccins et questions pour le médecin", ModuleIcons.Health, 0, hues(165f)),
    ELDERS("Proches âgés", "Prendre des nouvelles, les passages, et un écran à gros boutons", Icons.Filled.Call, 1, hues(20f)),
    SPORT("Sport et bien-être", "Tes séances dictées après l'effort, et tes progrès", ModuleIcons.Sport, 2, hues(100f)),
    CELLAR("Cave et bar", "Tes bouteilles, l'accord avec le dîner et des cocktails avec ce que tu as", ModuleIcons.Glass, 0, hues(325f)),
    WARDROBE("Garde-robe", "Tes vêtements en photo et une tenue selon la météo", ModuleIcons.Shirt, 1, hues(265f)),
    LIBRARY("Bibliothèque", "Tes livres lus, prêtés, à rendre, et une idée pour le prochain", ModuleIcons.Books, 2, hues(35f)),
    SCREEN("Soirée écran", "Les films et séries à voir, et un choix pour ce soir", ModuleIcons.Screen, 0, hues(235f)),
    MUSIC("Musique", "Pause, suivant, et tes ambiances à lancer d'un mot", ModuleIcons.Music, 1, hues(290f)),
    PROJECTS("Voyages et projets", "La valise, les étapes et le budget, une chose à la fois", ModuleIcons.Suitcase, 2, hues(195f)),
    OUTINGS("Sorties", "Tes idées de sorties, choisies selon le temps et tes soirs libres", Icons.Filled.Place, 0, hues(130f)),
    HOMEWORK("Devoirs", "Ce qu'il y a à faire, et des cartes pour réviser", Icons.Filled.Create, 1, hues(55f));

    val color: Color get() = PEBBLE_COLORS.getOrElse(pebble) { Color(0xFFA9DDB0) }

    /** Toujours là, sans rien activer. */
    val core get() = ordinal <= NOTIFICATIONS.ordinal

    companion object { val CATALOGUE = entries.filter { !it.core } }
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
/** Un paysage entier à partir d'une teinte, de 0 à 360. */
private fun hues(hue: Float) = listOf(
    Color.hsl(hue, 0.75f, 0.88f), Color.hsl((hue + 25) % 360, 0.9f, 0.96f), Color.hsl(hue, 0.55f, 0.76f), Color.hsl(hue, 0.42f, 0.58f), Color.hsl(hue, 0.42f, 0.29f),
)

/** L'app qui reçoit ce type d'entrée. */
internal val EntryKind.app: MiniApp
    get() = when (this) {
        EntryKind.NOTE, EntryKind.ACTION -> MiniApp.NOTES
        EntryKind.EVENT, EntryKind.DEPARTURE -> MiniApp.AGENDA
        EntryKind.SHOPPING, EntryKind.MEAL, EntryKind.PANTRY -> MiniApp.KITCHEN
        // Une fiche connaît son app : voir EntryForm.app.
        EntryKind.CARD -> MiniApp.PEOPLE
    }

/** [news] : la dernière nouvelle de chaque app, à la place de sa description. [added] : les apps du catalogue activées. */
@Composable
internal fun AppsScreen(news: Map<MiniApp, String>, added: Set<MiniApp>, onCatalogue: () -> Unit, onOpen: (MiniApp) -> Unit) {
    val pebbles = LocalLook.current == Look.PEBBLES
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(if (pebbles) 6.dp else 14.dp),
    ) {
        Text("Apps", Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineLarge)
        MiniApp.entries.filter { it.core }.forEach { app ->
            val line = news[app] ?: app.description
            if (pebbles) PebbleApp(app, line) { onOpen(app) } else SceneApp(app, line) { onOpen(app) }
        }
        MiniApp.CATALOGUE.filter { it in added }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(if (pebbles) 6.dp else 14.dp)) {
                pair.forEach { app -> SmallApp(app, news[app] ?: app.description, Modifier.weight(1f).fillMaxHeight()) { onOpen(app) } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        OutlinedButton(onCatalogue, Modifier.align(Alignment.CenterHorizontally).padding(vertical = 8.dp)) { Text("Ajouter des apps") }
    }
}

/** Une app du catalogue : deux par ligne, pour que la liste reste courte. */
@Composable
private fun SmallApp(app: MiniApp, line: String, modifier: Modifier, onOpen: () -> Unit) {
    val pebbles = LocalLook.current == Look.PEBBLES
    val night = LocalSky.current.night && !pebbles
    val colors = if (night) app.scene.map { it.byNight() } else app.scene
    Column(
        modifier.clip(if (pebbles) PebbleShape(app.pebble) else MaterialTheme.shapes.large)
            .background(if (pebbles) app.color else colors[0]).clickable(onClick = onOpen).heightIn(min = 132.dp)
            .padding(horizontal = if (pebbles) 22.dp else 16.dp, vertical = 16.dp),
        Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        val ink = if (pebbles) MaterialTheme.colorScheme.onSurface else if (night) Color.White else colors.last()
        AppArt(app, Modifier.size(76.dp))
        Text(app.label, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 2)
        Text(line, style = MaterialTheme.typography.bodySmall, color = ink, maxLines = if (pebbles) 2 else 3, overflow = TextOverflow.Ellipsis)
    }
}

/** Toutes les apps du catalogue, avec ce qu'elles font, à activer une par une. */
@Composable
internal fun CatalogueScreen(added: Set<MiniApp>, onChange: (MiniApp, Boolean) -> Unit) {
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            Text(
                "Active celles qui te servent. Le chat leur confie alors ce que tu dis. Désactiver une app garde tout ce qu'elle contient.",
                Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(MiniApp.CATALOGUE, key = { it.name }) { app ->
            val on = app in added
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(on, role = Role.Switch) { onChange(app, it) }.padding(vertical = 10.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                AppArt(app, Modifier.clip(MaterialTheme.shapes.medium).background(if (LocalLook.current == Look.PEBBLES) app.color else if (LocalSky.current.night) app.scene[0].byNight() else app.scene[0]).size(64.dp).padding(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.label, style = MaterialTheme.typography.titleMedium)
                    Text(app.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(on, null)
            }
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
    OpenPage(app.label, onBack, content)
}

@Composable
internal fun OpenPage(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Toutes les apps") }
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        content()
    }
}
