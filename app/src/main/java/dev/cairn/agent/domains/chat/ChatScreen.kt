package dev.cairn.agent.domains.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.cairn.agent.R
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.domains.items.whenLabel
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.kitchenPreview
import dev.cairn.agent.domains.modules.line
import dev.cairn.agent.domains.modules.typeOf
import dev.cairn.agent.shared.ui.LocalLook
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.LookHeader
import dev.cairn.agent.shared.ui.PebbleShape
import java.time.LocalDate
import java.time.ZoneId

internal class ChatActions(
    val send: (String) -> Unit,
    val speak: () -> Unit,
    val brainstorm: () -> Unit,
    val add: (message: Long, index: Int) -> Unit,
    val addAll: (message: ChatMessage) -> Unit,
    val edit: (message: Long, index: Int) -> Unit,
    val drop: (message: Long, index: Int) -> Unit,
    val openApp: (MiniApp) -> Unit,
    val clear: () -> Unit,
    val misread: (message: Long) -> Unit,
    val undoMisread: (misreading: Long) -> Unit,
)

private val EXAMPLES = listOf("Il faut du lait et des œufs", "Appeler le garage demain", "Qu'est-ce que j'ai demain ?")

@Composable
internal fun ChatScreen(
    messages: List<ChatMessage>, rereading: Long?, misread: Set<Long>, kitchen: KitchenState, today: LocalDate, zone: ZoneId, actions: ChatActions,
) {
    var text by rememberSaveable { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        LookHeader(
            "Cairn", if (messages.isEmpty()) 190.dp else 84.dp, pile = true,
            actions = {
                if (messages.isNotEmpty()) TextButton({ confirmClear = true }) { Text("Effacer", color = MaterialTheme.colorScheme.onSurface) }
                Button(
                    actions.brainstorm,
                    colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface),
                ) { Text("Brainstorming") }
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) Welcome(actions.send) else Conversation(messages, rereading, misread, kitchen, today, zone, actions)
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            TextField(
                text, { text = it }, Modifier.weight(1f).semantics { contentDescription = "Message à Cairn" },
                placeholder = { Text("Dis-moi…") }, maxLines = 5, shape = RoundedCornerShape(28.dp),
                trailingIcon = { IconButton(actions.speak) { Icon(painterResource(R.drawable.ic_brainstorm_mic), "Parler") } },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            FilledIconButton({ actions.send(text); text = "" }, Modifier.size(52.dp), enabled = text.isNotBlank()) {
                Icon(Icons.AutoMirrored.Filled.Send, "Envoyer")
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Effacer la conversation ?") },
            text = { Text("Ce que tu as ajouté reste dans tes apps.") },
            confirmButton = { TextButton({ confirmClear = false; actions.clear() }) { Text("Tout effacer") } },
            dismissButton = { TextButton({ confirmClear = false }) { Text("Garder") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Welcome(onExample: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally,
    ) {
        Text("Qu'est-ce que tu as en tête ?", style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(
            "Écris ou parle. J'en tire les actions, et tu valides.",
            textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            EXAMPLES.forEach { example -> SuggestionChip({ onExample(example) }, { Text(example) }) }
        }
    }
}

@Composable
private fun Conversation(
    messages: List<ChatMessage>, rereading: Long?, misread: Set<Long>, kitchen: KitchenState, today: LocalDate, zone: ZoneId, actions: ChatActions,
) {
    val state = rememberLazyListState()
    // La liste est inversée : l'indice 0 est le dernier message.
    LaunchedEffect(messages.last().id) { state.animateScrollToItem(0) }
    LazyColumn(
        Modifier.fillMaxSize(), state, contentPadding = PaddingValues(16.dp), reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        items(messages.asReversed(), key = { it.id }) { message ->
            if (message.mine) Mine(message.text)
            else Reply(message, message === messages.last(), message.id == rereading, message.misread?.takeIf { it in misread }, kitchen, today, zone, actions)
        }
    }
}

@Composable
private fun Mine(text: String) {
    Box(Modifier.fillMaxWidth().padding(start = 48.dp), Alignment.CenterEnd) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
            Text(text, Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
        }
    }
}

@Composable
private fun Reply(
    message: ChatMessage, latest: Boolean, rereading: Boolean, misreading: Long?, kitchen: KitchenState, today: LocalDate, zone: ZoneId, actions: ChatActions,
) {
    Column(Modifier.fillMaxWidth().padding(end = 24.dp), Arrangement.spacedBy(8.dp)) {
        Text(
            message.text, if (latest) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier,
            style = if (message.proposals.isEmpty()) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
        )
        message.proposals.forEachIndexed { index, proposal ->
            ProposalCard(proposal, kitchen, today, zone, message.id, index, actions)
        }
        if (rereading) Text("Je relis ta phrase…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Une proposition relue remplace la note ou s'y ajoute : à choisir une par une.
        if (message.proposals.none { it.suggested } && message.proposals.count { it.status == ProposalStatus.PENDING && !it.form.incomplete } > 1) {
            Button({ actions.addAll(message) }) { Text("Tout ajouter") }
        }
        if (misreading == null) {
            TextButton({ actions.misread(message.id) }) { Text("Mal compris", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Phrase gardée", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ actions.undoMisread(misreading) }) { Text("Annuler") }
        }
    }
}

private val CARD_BUTTON = PaddingValues(horizontal = 18.dp, vertical = 8.dp)

@Composable
private fun CardButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) =
    Button(onClick, contentPadding = CARD_BUTTON, content = content)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProposalCard(
    proposal: Proposal, kitchen: KitchenState, today: LocalDate, zone: ZoneId, message: Long, index: Int, actions: ChatActions,
) {
    val form = proposal.form
    val app = form.app
    val order = form.card?.let { typeOf(it.type) }?.command == true
    val pebbles = LocalLook.current == Look.PEBBLES
    val quiet = if (pebbles) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        Modifier.fillMaxWidth(), if (pebbles) PebbleShape(app.pebble) else MaterialTheme.shapes.large,
        if (pebbles) app.color else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(start = if (pebbles) 26.dp else 18.dp, end = 12.dp, top = 14.dp, bottom = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(app.icon, null, Modifier.size(18.dp), tint = quiet)
                Text("${app.label} · ${form.label}" + if (proposal.suggested) " · relu" else "", style = MaterialTheme.typography.labelLarge, color = quiet)
            }
            Text(summary(form, kitchen), style = MaterialTheme.typography.titleLarge)
            details(form, today, zone)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = quiet) }
            FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(6.dp), Arrangement.Center) {
                when (proposal.status) {
                    ProposalStatus.PENDING -> {
                        if (form.incomplete) CardButton({ actions.edit(message, index) }) { Text("Compléter") }
                        else {
                            CardButton({ actions.add(message, index) }) { Text(if (!order) "Ajouter" else if (app == MiniApp.MUSIC) "Lancer" else "Valider") }
                            if (!order) FilledTonalButton(
                                { actions.edit(message, index) }, contentPadding = CARD_BUTTON,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    if (pebbles) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.onSurface,
                                ),
                            ) { Text("Modifier") }
                        }
                        TextButton({ actions.drop(message, index) }) { Text("Ignorer") }
                    }
                    ProposalStatus.ADDED -> {
                        Text(if (order) "Fait" else "Ajouté", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelLarge)
                        TextButton({ actions.openApp(app) }) { Text("Ouvrir ${app.label}") }
                    }
                    ProposalStatus.DROPPED -> Text(
                        "Mis de côté", Modifier.padding(bottom = 8.dp),
                        style = MaterialTheme.typography.labelLarge, color = quiet,
                    )
                }
            }
        }
    }
}

@Composable
private fun summary(form: EntryForm, kitchen: KitchenState): String {
    val target = form.kind.kitchen ?: return form.title
    return remember(form) { kitchenPreview(target, form.text, kitchen) }
}

private fun details(form: EntryForm, today: LocalDate, zone: ZoneId): String? = listOfNotNull(
    form.card?.line(today)?.ifEmpty { null },
    form.millis(zone)?.let { whenLabel(it, form.time != null, today, zone) },
    form.repeat?.label(),
    form.location.takeIf { it.isNotBlank() }?.let { "chez $it" },
    "Important".takeIf { form.importance == Importance.HIGH },
    form.details.takeIf { it.isNotBlank() && form.kind.kitchen == null },
).joinToString(" · ").ifEmpty { null }
