package dev.cairn.agent.domains.modules

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.items.Repeat
import dev.cairn.agent.domains.items.RepeatUnit
import dev.cairn.agent.domains.items.dayLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Lit le texte d'une photo, sur le téléphone. Null : illisible. */
internal typealias PhotoReader = suspend (Uri) -> List<String>?

private val CARD_SAVER = Saver<Card, String>({ it.toJson().toString() }, { Card.fromJson(JSONObject(it)) })
private val REPEATS = listOf(
    null to "Jamais", Repeat(RepeatUnit.DAY) to "Tous les jours", Repeat(RepeatUnit.WEEK) to "Toutes les semaines",
    Repeat(RepeatUnit.MONTH) to "Tous les mois", Repeat(RepeatUnit.YEAR) to "Tous les ans",
)

/** Ajout et modification d'une fiche. [onSave] renvoie un message d'erreur, ou null. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardEditor(initial: Card, today: LocalDate, photos: CardPhotos, reader: PhotoReader, onSave: (Card) -> String?, onClose: () -> Unit) {
    val type = typeOf(initial.type) ?: return onClose()
    var card by rememberSaveable(stateSaver = CARD_SAVER) { mutableStateOf(initial) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(onBack = onClose)

    fun save() {
        val title = card.title.trim()
        status = if (title.isEmpty()) "Écris d'abord : ${type.titleLabel.lowercase()}."
        // Ni mots en trop, ni nombre illisible : ils fausseraient les totaux.
        else type.fields.firstOrNull { it.kind == FieldKind.NUMBER && card[it.key].isNotEmpty() && card.number(it.key) == null }?.let { "${it.label} : écris seulement un nombre." }
            ?: onSave(card.copy(title = title, values = card.values.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }))
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp),
    ) {
        Text(type.label, style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            card.title, { card = card.copy(title = it) }, Modifier.fillMaxWidth(), label = { Text(type.titleLabel) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        type.due?.let { label -> DateField(label, card.due, today) { date -> card = card.copy(due = date, repeat = date?.let { card.repeat?.movedTo(it) }) } }
        if (type.repeats || card.repeat != null) Labelled("Répétition") {
            val base = card.due ?: today
            val current = card.repeat?.on(base)
            REPEATS.forEach { (repeat, label) ->
                FilterChip(current == repeat?.on(base), { card = card.copy(repeat = repeat?.on(base), due = if (repeat == null) card.due else base) }, { Text(label) })
            }
            // Un rythme dicté, plus précis que les choix proposés.
            if (current != null && REPEATS.none { (repeat, _) -> repeat?.on(base) == current }) FilterChip(true, {}, { Text(current.label()) })
        }
        type.fields.forEach { field -> FieldEditor(field, card, today) { card = it } }
        OutlinedTextField(
            card.notes, { card = card.copy(notes = it) }, Modifier.fillMaxWidth(), label = { Text("Notes, liens") }, minLines = 2,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        if (type.photo) PhotoField(card, today, photos, reader, { status = it }) { card = it }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        FlowRow(Modifier.padding(bottom = 24.dp), Arrangement.spacedBy(8.dp)) {
            Button(::save) { Text("Enregistrer") }
            TextButton(onClose) { Text("Annuler") }
        }
    }
}

@Composable
private fun FieldEditor(field: Field, card: Card, today: LocalDate, onChange: (Card) -> Unit) {
    // Le texte tel qu'il est tapé : l'espace final d'un mot en cours compte.
    fun set(value: String) = onChange(card.copy(values = card.values + (field.key to value)))
    when (field.kind) {
        FieldKind.DATE -> DateField(field.label, card.date(field.key), today) { set(it?.toString().orEmpty()) }
        FieldKind.CHOICE -> Labelled(field.label) {
            (field.options + card[field.key]).filter { it.isNotEmpty() }.distinct().forEach { option ->
                FilterChip(card[field.key] == option, { set(if (card[field.key] == option) "" else option) }, { Text(option) })
            }
        }
        FieldKind.STARS -> Labelled(field.label) {
            (1..5).forEach { stars -> FilterChip(card[field.key] == "$stars", { set(if (card[field.key] == "$stars") "" else "$stars") }, { Text("$stars ★") }) }
        }
        else -> OutlinedTextField(
            card[field.key], ::set, Modifier.fillMaxWidth(),
            label = { Text(if (field.unit.isEmpty()) field.label else "${field.label} (${field.unit})") },
            minLines = if (field.kind == FieldKind.LIST || field.kind == FieldKind.LONG) 3 else 1,
            keyboardOptions = when (field.kind) {
                FieldKind.NUMBER -> KeyboardOptions(keyboardType = KeyboardType.Decimal)
                FieldKind.PHONE -> KeyboardOptions(keyboardType = KeyboardType.Phone)
                else -> KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateField(label: String, date: LocalDate?, today: LocalDate, onChange: (LocalDate?) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Labelled(label) {
        OutlinedButton({ picking = true }) { Text(date?.let { dayLabel(it, today) } ?: "Choisir une date") }
        if (date != null) TextButton({ onChange(null) }) { Text("Retirer") }
    }
    if (picking) {
        // Le sélecteur compte les jours en UTC.
        val state = rememberDatePickerState((date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton({
                    picking = false
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ picking = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
}

/** La photo reste sur le téléphone, et le téléphone y lit ce qu'il peut pour remplir la fiche. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoField(card: Card, today: LocalDate, photos: CardPhotos, reader: PhotoReader, say: (String?) -> Unit, onChange: (Card) -> Unit) {
    val scope = rememberCoroutineScope()
    var taking by rememberSaveable { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf(false) }
    // Ce qui a été tapé pendant la lecture ne doit pas être perdu.
    val latest = androidx.compose.runtime.rememberUpdatedState(card)

    fun use(name: String) {
        onChange(latest.value.copy(photo = name))
        reading = true
        scope.launch {
            val lines = try { reader(photos.uri(name)) } finally { reading = false }
            val current = latest.value.copy(photo = name)
            val read = if (lines.isNullOrEmpty()) current else moduleOf(current)?.readPhoto(current, lines, today) ?: current
            onChange(read)
            say(if (read != current) "Rempli d'après la photo : relis avant d'enregistrer." else null)
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        taking?.let { if (taken) use(it) else photos.forget(it) }
        taking = null
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { photos.import(uri)?.let(::use) ?: say("Cette photo ne s'ouvre pas.") }
    }
    card.photo?.let { CardPhoto(it, photos, Modifier.fillMaxWidth().heightIn(max = 240.dp)) }
    if (reading) Text("Lecture de la photo…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({
            val name = photos.newName()
            taking = name
            runCatching { camera.launch(photos.uri(name)) }.onFailure { say("Aucun appareil photo sur ce téléphone.") }
        }) { Text("Photographier") }
        TextButton({ gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Choisir une photo") }
        if (card.photo != null) TextButton({ onChange(card.copy(photo = null)) }) { Text("Retirer la photo") }
    }
}
