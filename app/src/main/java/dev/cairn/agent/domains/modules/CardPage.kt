package dev.cairn.agent.domains.modules

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.QuickLink
import dev.cairn.agent.domains.items.dayLabel
import dev.cairn.agent.domains.items.directions
import dev.cairn.agent.domains.items.open
import dev.cairn.agent.domains.items.quickLinks
import java.time.LocalDate

private const val PHOTO_SIDE = 1200

/** Une fiche en grand : tout ce qu'elle contient, et ce qu'on peut en faire. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardPage(
    card: Card, today: LocalDate, photos: CardPhotos, onCheck: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit, onBack: () -> Unit,
) {
    val context = LocalContext.current
    val type = typeOf(card.type) ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp)) {
        Column {
            Text(type.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer { Text(card.title, style = MaterialTheme.typography.headlineSmall) }
        }
        card.photo?.let { CardPhoto(it, photos, Modifier.fillMaxWidth().heightIn(max = 320.dp)) } ?: CardDrawing(card, 140.dp)
        facts(card, type, today).forEach { (label, value) ->
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer { Text(value, style = MaterialTheme.typography.bodyLarge) }
            }
        }
        if (card.notes.isNotBlank()) SelectionContainer { Text(card.notes, style = MaterialTheme.typography.bodyLarge) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (type.checkable) Button(onCheck) { Text(if (card.done) "À refaire" else "Fait") }
            links(card, type).forEach { link -> OutlinedButton({ context.open(link) }) { Text(link.label) } }
            OutlinedButton(onEdit) { Text("Modifier") }
            // Un tap de trop se rattrape avec Annuler, juste après.
            TextButton(onDelete) { Text("Supprimer") }
        }
        TextButton(onBack) { Text("Retour à la liste") }
    }
}

private fun facts(card: Card, type: CardType, today: LocalDate): List<Pair<String, String>> = buildList {
    card.nextDue(today)?.let { add((type.due ?: "Date") to "${dayLabel(it, today)}, ${inDays(it, today)}") }
    card.repeat?.let { add("Répétition" to it.label()) }
    type.fields.forEach { field ->
        val value = card[field.key].ifEmpty { return@forEach }
        add(field.label to when (field.kind) {
            FieldKind.DATE -> card.date(field.key)?.let { dayLabel(it, today) } ?: value
            FieldKind.STARS -> "★".repeat(value.toIntOrNull()?.coerceIn(0, 5) ?: 0)
            FieldKind.LIST -> card.list(field.key).joinToString("\n") { "• $it" }
            FieldKind.NUMBER -> "${value.replace('.', ',')} ${field.unit}".trim()
            else -> value
        })
    }
}

private fun links(card: Card, type: CardType): List<QuickLink> = (
    type.fields.filter { it.kind == FieldKind.PHONE && card[it.key].isNotEmpty() }.map { callLink(card.title, card[it.key]) } +
        listOfNotNull(card["adresse"].ifEmpty { null }?.let(::directions)) + quickLinks(card.notes)
    ).distinctBy { it.uri }.take(4)

@Composable
internal fun CardPhoto(name: String, photos: CardPhotos, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, name) { value = photos.load(name, PHOTO_SIDE)?.asImageBitmap() }
    image?.let { Image(it, "Photo de la fiche", modifier.clip(MaterialTheme.shapes.large), contentScale = ContentScale.Fit) }
}
