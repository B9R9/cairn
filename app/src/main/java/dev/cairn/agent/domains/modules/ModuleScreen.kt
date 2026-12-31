package dev.cairn.agent.domains.modules

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.cairn.agent.R
import dev.cairn.agent.domains.apps.AppBanner
import dev.cairn.agent.domains.items.SectionTitle
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.shared.ui.RoundCheck

/** Ce que l'écran d'une app demande au reste de Cairn. */
internal class ModuleActions(
    /** Ouvre le micro du chat : il range ensuite dans la bonne app. */
    val speak: () -> Unit,
    val say: (String) -> Unit,
    val play: (Card) -> Unit,
    val search: (OnlineAsk) -> Unit,
    /** Montre la suite des résultats en ligne. */
    val more: (dev.cairn.agent.domains.apps.MiniApp) -> Unit,
)

/** Au-delà, une liste est repliée : elle ne doit pas peser. */
private const val VISIBLE = 5

/** L'écran commun à toutes les apps du catalogue : ce que l'app a déduit, puis ses fiches, puis de quoi en ajouter une d'une phrase. */
@Composable
internal fun ModuleScreen(
    module: Module, view: ModuleView, manage: ManageModules, photos: CardPhotos, reader: PhotoReader,
    /** La fiche ouverte. */
    openCard: Long?, onOpenCard: (Long?) -> Unit, onNext: () -> Unit, actions: ModuleActions,
) {
    val context = LocalContext.current
    /** La fiche en cours de saisie, en JSON : elle survit à une rotation. */
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var simple by rememberSaveable { mutableStateOf(false) }
    val card = view.cards.find { it.id == openCard }

    editing?.let { text ->
        val initial = remember(text) { Card.fromJson(org.json.JSONObject(text)) }
        CardEditor(initial, view.today, photos, reader, onSave = { manage.save(listOf(it)).also { problem -> if (problem == null) editing = null } }, onClose = { editing = null })
        return
    }
    if (simple) return SimpleScreen(view) { simple = false }
    if (card != null) {
        BackHandler { onOpenCard(null) }
        CardPage(card, view.today, photos, onCheck = { manage.check(card) }, onEdit = { editing = card.toJson().toString() }, onDelete = { onOpenCard(null); manage.remove(card) }) { onOpenCard(null) }
        return
    }

    fun does(what: Does) = when (what) {
        is Does.Save -> { manage.save(what.cards); onNext() }
        Does.Next -> onNext()
        is Does.Open -> context.open(what.link)
        is Does.Search -> actions.search(what.ask)
        is Does.More -> actions.more(what.app)
        is Does.Say -> actions.say(what.text)
        is Does.Play -> actions.play(what.order)
        Does.Simple -> simple = true
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        CardList(module, view, Modifier.weight(1f), ::does, manage::check) { onOpenCard(it.id) }
        val message by manage.message.collectAsState()
        message?.let { shown ->
            Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.shapes.medium, MaterialTheme.colorScheme.secondaryContainer) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(shown.text, Modifier.weight(1f).padding(vertical = 12.dp))
                    if (shown.undo != null) TextButton(manage::undo) { Text("Annuler") }
                    TextButton(manage::dismiss) { Text("OK") }
                }
            }
        }
        AddRow(module, onSpeak = actions.speak, onNew = { editing = Card(it.id, "").toJson().toString() }) { text ->
            editing = understood(module, view, manage, text, actions.play)?.toJson()?.toString()
        }
    }
}

/** Range [text] dans l'app. Ce qui n'est pas compris devient une fiche à compléter, renvoyée ici. */
private fun understood(module: Module, view: ModuleView, manage: ManageModules, text: String, play: (Card) -> Unit): Card? {
    val reader = ModuleReader(listOf(module), view)
    val cards = reader.readWhole(text) ?: text.lines().filter { it.isNotBlank() }.map { line -> reader.read(line.trim().replace('’', '\'')) }.takeIf { null !in it }?.filterNotNull()
    if (!cards.isNullOrEmpty()) {
        if (cards.all { it.type == MusicModule.ORDER_ID }) cards.forEach(play) else manage.addAll(cards)
        return null
    }
    reader.answer(text)?.let { manage.say(it); return null }
    if (text.trimEnd().endsWith("?")) { manage.say("Je n'ai pas la réponse dans ${module.app.label}."); return null }
    return Card(module.types.first { !it.command }.id, title(text))
}

@Composable
private fun CardList(module: Module, view: ModuleView, modifier: Modifier, does: (Does) -> Unit, onCheck: (Card) -> Unit, onOpen: (Card) -> Unit) {
    var unfolded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val highlights = remember(module, view) { module.highlights(view) }
    LazyColumn(modifier.fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "picture") { AppBanner(module.app) }
        val empty = module.types.none { type -> view.of(type).isNotEmpty() }
        if (empty) item {
            Text(
                "Rien ici pour l'instant. Écris en bas ou dis-le au chat, par exemple « ${module.hint} ».",
                Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(highlights) { HighlightCard(it, does) }
        module.types.filter { !it.command }.forEach { type ->
            val cards = view.open(type).sortedWith(compareBy<Card, java.time.LocalDate?>(nullsLast()) { it.nextDue(view.today) }.thenByDescending { it.createdAt }.thenByDescending { it.id })
            val done = view.of(type).filter { it.done }.sortedByDescending { it.id }
            if (cards.isEmpty() && done.isEmpty()) return@forEach
            item(key = "title:${type.id}") { SectionTitle(type.plural) }
            fun rows(list: List<Card>) = items(list, key = { it.id }) { CardRow(it, view, onCheck, onOpen) }
            rows(if (type.id in unfolded) cards else cards.take(VISIBLE))
            if (cards.size > VISIBLE) item(key = "more:${type.id}") { Fold("Voir tout", type.id, unfolded) { unfolded = it } }
            if (done.isNotEmpty()) {
                val key = "done:${type.id}"
                if (key in unfolded) rows(done)
                item(key = key) { Fold("Voir ce qui est fait", key, unfolded) { unfolded = it } }
            }
        }
    }
}

@Composable
private fun Fold(label: String, key: String, open: List<String>, onChange: (List<String>) -> Unit) {
    val isOpen = key in open
    TextButton({ onChange(if (isOpen) open - key else open + key) }, Modifier.padding(horizontal = 16.dp)) { Text(if (isOpen) "Replier" else label) }
}

@Composable
private fun CardRow(card: Card, view: ModuleView, onCheck: (Card) -> Unit, onOpen: (Card) -> Unit) {
    val checkable = typeOf(card.type)?.checkable == true
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(card) }.heightIn(min = 60.dp).padding(start = if (checkable) 8.dp else 20.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checkable) Box(Modifier.size(52.dp), Alignment.Center) { RoundCheck(card.done, { onCheck(card) }, "Fait : ${card.title}") }
        CardDrawing(card, 48.dp, Modifier.padding(end = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(card.title, style = MaterialTheme.typography.titleMedium, textDecoration = if (card.done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = card.line(view.today)
            if (line.isNotEmpty()) Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AddRow(module: Module, onSpeak: () -> Unit, onNew: (CardType) -> Unit, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var choosing by remember { mutableStateOf(false) }
    val types = module.types.filter { !it.command }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
        Box {
            IconButton({ if (types.size == 1) onNew(types[0]) else choosing = true }) { Icon(Icons.Filled.Add, "Nouvelle fiche") }
            DropdownMenu(choosing, { choosing = false }) {
                types.forEach { type -> DropdownMenuItem({ Text(type.label) }, { choosing = false; onNew(type) }) }
            }
        }
        OutlinedTextField(
            text, { text = it }, Modifier.weight(1f).semantics { contentDescription = "Dire à ${module.app.label}" },
            placeholder = { Text(module.hint, maxLines = 2, overflow = TextOverflow.Ellipsis) }, maxLines = 5,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        IconButton(onSpeak) { Icon(painterResource(R.drawable.ic_brainstorm_mic), "Parler") }
        FilledIconButton({ onSend(text); text = "" }, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Envoyer") }
    }
}
