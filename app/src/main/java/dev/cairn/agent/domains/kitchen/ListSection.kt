package dev.cairn.agent.domains.kitchen

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.domains.items.SectionTitle
import dev.cairn.agent.domains.items.open

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListSection(state: KitchenState, kitchen: ManageKitchen, photos: ReceiptPhotos, toast: (String) -> Unit) {
    val context = LocalContext.current
    val list = remember(state) { shoppingList(state) }
    var online by rememberSaveable { mutableStateOf(false) }
    fun share(text: String) = context.open(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)
    )
    if (online) {
        PrismaBasket(
            list.toBuy.filter { it.key !in state.cart }, onSend = { share(prismaRequest(state)) },
            onCopy = {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Coursy", prismaRequest(state)))
                toast("Demande copiée.")
            },
            onBack = { online = false },
        )
        return
    }
    val checked = list.toBuy.count { it.key in state.cart }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        if (list.toBuy.isEmpty()) item { Quiet("Rien à acheter. Ajoute un repas, ou un article en bas.") }
        else item {
            FlowRow(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp), Arrangement.spacedBy(8.dp)) {
                val left = checked < list.toBuy.size
                Button({ share(shoppingNote(state)) }, enabled = left) { Text("Envoyer en note") }
                OutlinedButton({ online = true }, enabled = left) { Text("Panier Prisma") }
            }
        }
        list.toBuy.groupBy { it.item.aisle }.forEach { (aisle, lines) ->
            item(key = aisle.name) { SectionTitle(aisle.label) }
            items(lines, key = { it.key }) { line ->
                BuyRow(line, state.rules, line.key in state.cart, { kitchen.check(line.key, it) }) { kitchen.alreadyHave(line.key) }
            }
        }
        if (list.toBuy.isNotEmpty()) item {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) {
                Text(
                    "La croix veut dire : on l'a déjà. Au retour, range au placard ce que tu as coché.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(kitchen::putAway, enabled = checked > 0) {
                    Text(when (checked) { 0 -> "Ranger les articles cochés"; 1 -> "Ranger 1 article"; else -> "Ranger $checked articles" })
                }
            }
        }
        if (list.toBuy.isNotEmpty()) item { ReceiptButtons(photos) }
        if (list.atHome.isNotEmpty()) {
            item { SectionTitle("Déjà à la maison", list.atHome.size) }
            item { Quiet(list.atHome.joinToString { it.item.name }) }
        }
    }
}

@Composable
private fun BuyRow(line: ShoppingLine, rules: FoodRules, checked: Boolean, onCheck: (Boolean) -> Unit, onHave: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable { onCheck(!checked) }.heightIn(min = 56.dp).padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheck, Modifier.semantics { contentDescription = "Pris : ${line.item.name}" })
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                line.item.name, style = MaterialTheme.typography.bodyLarge,
                color = if (checked) quiet else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (checked) TextDecoration.LineThrough else null,
            )
            val note = listOfNotNull(line.meals.joinToString().ifEmpty { null }, line.atHome?.let { "déjà $it à la maison" })
            if (note.isNotEmpty()) Text(note.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = quiet)
            AlertText(remember(line.item.name, rules) { rules.alerts(line.item.name) })
        }
        Text(line.label, style = MaterialTheme.typography.bodyMedium)
        IconButton(onHave) { Icon(Icons.Filled.Close, "On a déjà : ${line.item.name}", tint = quiet) }
    }
}

/** L'app ne se connecte jamais au magasin : elle prépare la demande et les recherches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrismaBasket(lines: List<ShoppingLine>, onSend: () -> Unit, onCopy: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    BackHandler(onBack = onBack)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { TextButton(onBack, Modifier.padding(start = 4.dp)) { Text("Retour à la liste") } }
        item {
            Quiet(
                "Connecte-toi toi-même sur s-kaupat.fi depuis ton ordinateur, puis donne cette demande à Claude. " +
                    "Il remplit le panier et s'arrête avant le paiement."
            )
        }
        item {
            FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
                Button(onSend) { Text("Envoyer la demande") }
                OutlinedButton(onCopy) { Text("Copier") }
            }
        }
        item { SectionTitle("Ou article par article", lines.size) }
        items(lines, key = { it.key }) { line ->
            val name = finnish(line.item)
            ListItem(
                headlineContent = { Text(line.item.name) },
                supportingContent = { Text(name ?: "Nom finnois inconnu") },
                trailingContent = { Text(line.label) },
                modifier = if (name == null) Modifier
                else Modifier.clickable { context.open(QuickLink(name, prismaSearch(name))) },
            )
        }
    }
}
