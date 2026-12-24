package dev.cairn.agent.domains.sharing

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.whenLabel
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

/** Personnes avec qui partager. Toucher une personne ouvre son téléphone simulé. */
@Composable
internal fun PeopleScreen(
    people: List<PersonEntity>,
    shared: List<SharedItem>,
    sharing: ManageSharing,
    today: LocalDate,
    zone: ZoneId,
    /** Texte écrit depuis un téléphone simulé. */
    onReceive: suspend (from: PersonEntity, text: String, role: PersonRole) -> Unit,
    /** Personne dont le téléphone simulé est ouvert. */
    openId: Long?,
    onOpen: (Long?) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var edited by remember { mutableStateOf<PersonEntity?>(null) }

    val peer = people.find { it.id == openId }
    if (peer != null) {
        PeerScreen(
            peer, people, shared, today, zone,
            onRespond = { itemId, response -> scope.launch { sharing.respond(itemId, peer.id, response) } },
            onSend = { text, role -> scope.launch { onReceive(peer, text, role) } },
            onBack = { onOpen(null) },
        )
        return
    }

    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize()) {
        item { Title("Personnes et partage", onBack) }
        item {
            Quiet(
                "Connexion simulée : rien ne quitte ce téléphone. Touche une personne pour voir Cairn de son côté, " +
                    "répondre à sa place ou t'envoyer un item."
            )
        }
        items(people, key = { it.id }) { person ->
            val waiting = shared.count { !it.done && it.awaits(person.id) }
            ListItem(
                headlineContent = { Text(person.name) },
                supportingContent = {
                    Text(
                        listOfNotNull(
                            person.nicknames.ifEmpty { null },
                            when (waiting) {
                                0 -> null
                                1 -> "1 réponse attendue"
                                else -> "$waiting réponses attendues"
                            },
                        ).joinToString(" · ").ifEmpty { "Voir son téléphone" }
                    )
                },
                trailingContent = {
                    IconButton({ edited = person }) { Icon(Icons.Filled.Edit, "Modifier ${person.name}") }
                },
                modifier = Modifier.clickable { onOpen(person.id) },
            )
        }
        item {
            OutlinedButton({ edited = PersonEntity(name = "") }, Modifier.padding(16.dp)) { Text("Ajouter une personne") }
        }
    }

    edited?.let { person ->
        PersonDialog(
            person,
            onSave = { sharing.savePerson(it) },
            onDelete = { scope.launch { sharing.deletePerson(person.id) } },
            onClose = { edited = null },
        )
    }
}

private fun SharedItem.awaits(personId: Long) =
    people.any { it.personId == personId && it.role == PersonRole.NEEDED && it.response == Response.PENDING }

@Composable
private fun PersonDialog(
    person: PersonEntity, onSave: suspend (PersonEntity) -> String?, onDelete: () -> Unit, onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf(person) }
    var problem by remember { mutableStateOf<String?>(null) }
    val isNew = person.id == 0L
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (isNew) "Nouvelle personne" else person.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    draft.name, { draft = draft.copy(name = it) }, label = { Text("Prénom") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                OutlinedTextField(
                    draft.nicknames, { draft = draft.copy(nicknames = it) },
                    label = { Text("Surnoms, séparés par des virgules") },
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (!isNew) Text("Retirer cette personne garde les items qu'elle t'a envoyés.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton({
                scope.launch {
                    problem = onSave(draft)
                    if (problem == null) onClose()
                }
            }) { Text("Enregistrer") }
        },
        dismissButton = {
            if (isNew) TextButton(onClose) { Text("Annuler") }
            else TextButton({ onDelete(); onClose() }) { Text("Retirer") }
        },
    )
}

/** Cairn vu depuis le téléphone de [peer] : seulement l'espace partagé. */
@Composable
private fun PeerScreen(
    peer: PersonEntity,
    people: List<PersonEntity>,
    shared: List<SharedItem>,
    today: LocalDate,
    zone: ZoneId,
    onRespond: (Long, Response) -> Unit,
    onSend: (String, PersonRole) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    var text by rememberSaveable { mutableStateOf("") }
    fun send(role: PersonRole) {
        onSend(text.trim(), role)
        text = ""
    }
    val open = shared.filter { !it.done }.sortedWith(compareByDescending<SharedItem> { it.awaits(peer.id) }.thenByDescending { it.itemId })

    LazyColumn(Modifier.fillMaxSize().imePadding()) {
        item { Title("Téléphone de ${peer.name}", onBack) }
        item { Quiet("Simulation. ${peer.name} ne voit que les items partagés, jamais tes items privés.") }
        item {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Écrire à la place de ${peer.name}") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ send(PersonRole.NEEDED) }, enabled = text.isNotBlank()) { Text("Te demander") }
                    OutlinedButton({ send(PersonRole.CONCERNED) }, enabled = text.isNotBlank()) { Text("T'informer") }
                }
            }
        }
        items(open, key = { it.itemId }) { item ->
            HorizontalDivider()
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                Text(item.title, style = MaterialTheme.typography.bodyLarge)
                val author = when (item.authorId) {
                    null -> "De toi"
                    peer.id -> "De ${peer.name}"
                    else -> "De ${people.find { it.id == item.authorId }?.name.orEmpty()}"
                }
                val mine = item.people.find { it.personId == peer.id }
                val state = when {
                    mine == null -> null
                    mine.role == PersonRole.CONCERNED -> "Concerne ${peer.name}"
                    mine.response == Response.PENDING -> "Réponse attendue"
                    mine.response == Response.ACCEPTED -> "${peer.name} a accepté"
                    else -> "${peer.name} a refusé"
                }
                val others = item.people.filter { it.personId != peer.id && it.role == PersonRole.NEEDED }.mapNotNull { link ->
                    val name = if (link.personId == ME) "toi" else people.find { it.id == link.personId }?.name
                    name?.let { Involved(link.personId, it, link.role, link.response).label(shared = true) }
                }
                val moment = item.dueAt?.let { whenLabel(it, item.dueHasTime, today, zone) }
                Text(
                    (listOfNotNull(author, moment, state) + others).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.details.isNotBlank()) Text(item.details, style = MaterialTheme.typography.bodyMedium)
                if (item.awaits(peer.id)) RespondButtons { onRespond(item.itemId, it) }
            }
        }
        if (open.isEmpty()) item { Quiet("Aucun item partagé pour l'instant.") }
    }
}

@Composable
internal fun RespondButtons(onRespond: (Response) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ onRespond(Response.ACCEPTED) }) { Text("J'accepte") }
        OutlinedButton({ onRespond(Response.DECLINED) }) { Text("Je ne peux pas") }
    }
}

@Composable
private fun Title(text: String, onBack: () -> Unit) {
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Retour") }
        Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Quiet(text: String) {
    Text(
        text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
