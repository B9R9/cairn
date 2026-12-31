package dev.cairn.agent.domains.items

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.capture.clipboardText
import dev.cairn.agent.domains.departure.DepartureContext
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.kitchen.kitchenPreview
import dev.cairn.agent.domains.kitchen.kitchenTarget
import dev.cairn.agent.domains.sharing.PeopleField
import dev.cairn.agent.domains.sharing.PersonEntity
import dev.cairn.agent.domains.sharing.PersonRole
import dev.cairn.agent.domains.sharing.clashes
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.launch

/**
 * Ajout et modification. [onSave] renvoie un message d'erreur, ou null une fois l'entrée enregistrée.
 * À la modification, le type est fixe : chaque type a son propre stockage.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditorScreen(
    initial: EntryForm,
    isNew: Boolean,
    parser: ParseFrenchEvent,
    today: LocalDate,
    zone: ZoneId,
    people: List<PersonEntity>,
    /** Sert à signaler ce que les personnes choisies ont déjà au même moment. */
    feed: List<FeedEntry>,
    editedId: Long?,
    /** Pour reconnaître les courses et les repas de la famille. */
    kitchen: KitchenState,
    onSave: suspend (EntryForm, Map<Long, PersonRole>) -> String?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = rememberSaveable(saver = EntryForm.Saver) { initial }
    var form by rememberSaveable(stateSaver = EntryForm.Saver) { mutableStateOf(initial) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var dictating by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    fun close() = if (form == start) onClose() else confirmDiscard = true
    BackHandler { close() }

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        dictating = granted
        if (!granted) status = "Autorisation du micro refusée."
    }
    fun dictate() {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) dictating = true
        else microphone.launch(Manifest.permission.RECORD_AUDIO)
    }

    if (dictating) {
        VoiceScreen(
            onText = { form = form.withText(it, ItemSource.VOICE); status = null; dictating = false },
            onWrite = { dictating = false },
            onClose = { dictating = false },
        )
        return
    }

    fun save() {
        val problem = form.problem(System.currentTimeMillis(), zone)
        if (problem != null) {
            status = problem
            return
        }
        saving = true
        scope.launch {
            status = onSave(form, form.roles(people))
            saving = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "Nouvelle entrée" else "Modifier") },
                navigationIcon = { IconButton({ close() }) { Icon(Icons.Filled.Close, "Fermer") } },
                actions = {
                    Button({ save() }, Modifier.padding(end = 12.dp), enabled = !saving) { Text("Enregistrer") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            Arrangement.spacedBy(16.dp),
        ) {
            if (isNew) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EntryKind.entries.filter { it != EntryKind.CARD }.forEach { kind ->
                        FilterChip(form.kind == kind, { form = form.copy(kind = kind) }, { Text(kind.label) })
                    }
                }
            }

            val focus = remember { FocusRequester() }
            OutlinedTextField(
                form.title, { form = form.copy(title = it) }, Modifier.fillMaxWidth().focusRequester(focus),
                label = { Text(if (form.kind == EntryKind.DEPARTURE) "Destination" else "Description courte") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            if (isNew && form.title.isEmpty()) LaunchedEffect(Unit) { focus.requestFocus() }

            // Une heure impossible (« 25h ») fait échouer l'analyse : pas de suggestion.
            val detected = remember(form.title, form.date) {
                if (form.date != null) null else runCatching { parser.parse(form.title) }.getOrNull()
            }
            if (detected != null) {
                val suggested = form.withDetected(detected, zone)
                SuggestionChip(
                    { form = suggested },
                    {
                        val moment = whenLabel(suggested.millis(zone)!!, suggested.time != null, today, zone)
                        Text("${suggested.kind.label} : $moment")
                    },
                )
            }

            val target = form.kind.kitchen
            if (target != null) {
                Text(
                    remember(target, form.text, kitchen) { kitchenPreview(target, form.text, kitchen) },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (isNew) {
                val proposed = remember(form.text, kitchen) { kitchenTarget(form.text, kitchen) }
                if (proposed != null) {
                    SuggestionChip(
                        {
                            val date = detected?.takeIf { proposed == KitchenTarget.MEAL }?.let { form.withDetected(it, zone).date }
                            form = form.copy(kind = EntryKind.of(proposed), date = date ?: form.date)
                        },
                        { Text("Coursy, ${proposed.label.lowercase()} : ${kitchenPreview(proposed, form.text, kitchen)}") },
                    )
                }
            }

            status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }

            if (target != KitchenTarget.LIST && target != KitchenTarget.PANTRY) DateRow(form, today, zone) { form = it }

            if (form.repeats) {
                val choices = listOf(
                    null to "Jamais", Repeat(RepeatUnit.DAY) to "Tous les jours", Repeat(RepeatUnit.WEEK) to "Toutes les semaines",
                    Repeat(RepeatUnit.MONTH) to "Tous les mois", Repeat(RepeatUnit.YEAR) to "Tous les ans",
                )
                val base = form.date ?: today
                Field("Répétition") {
                    val current = form.repeat?.on(base)
                    choices.forEach { (repeat, label) ->
                        FilterChip(current == repeat?.on(base), { form = form.withRepeat(repeat, today) }, { Text(label) })
                    }
                    // Un rythme dicté, plus précis que les choix proposés.
                    if (choices.none { (repeat, _) -> repeat?.on(base) == current }) FilterChip(true, {}, { Text(current!!.label()) })
                }
            }

            if (form.kind == EntryKind.EVENT) {
                Field("Durée") {
                    (listOf(30L, 60L, 90L, 120L) + form.durationMin).distinct().sorted().forEach { minutes ->
                        FilterChip(form.durationMin == minutes, { form = form.copy(durationMin = minutes) }, { Text(durationLabel(minutes)) })
                    }
                }
                OutlinedTextField(
                    form.location, { form = form.copy(location = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Lieu") }, singleLine = true,
                )
            }
            if (form.kind == EntryKind.DEPARTURE) {
                Field("Contexte") {
                    DepartureContext.entries.forEach { type ->
                        FilterChip(form.context == type, { form = form.withContext(type) }, { Text(type.label) })
                    }
                }
                OutlinedTextField(
                    form.checklist, { form = form.copy(checklist = it) }, Modifier.fillMaxWidth(),
                    label = { Text("À emporter, un élément par ligne") }, minLines = 3,
                )
            }
            if (form.kind == EntryKind.NOTE || form.kind == EntryKind.ACTION) {
                Field("Importance") {
                    Importance.entries.forEach { level ->
                        FilterChip(form.importance == level, { form = form.copy(importance = level) }, { Text(level.label) })
                    }
                }
                OutlinedTextField(
                    form.details, { form = form.copy(details = it) }, Modifier.fillMaxWidth(),
                    label = { Text("Détails, liens, numéros") }, minLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            }
            if (target != null) {
                OutlinedTextField(
                    form.details, { form = form.copy(details = it) }, Modifier.fillMaxWidth(),
                    label = { Text(if (target == KitchenTarget.MEAL) "Ingrédients, si la recette est nouvelle" else "Autres articles") },
                    minLines = 3, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
            } else if (people.isNotEmpty()) People(form, people, feed, editedId, zone) { form = it }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ dictate() }) { Text("Dicter") }
                OutlinedButton({
                    val clip = clipboardText(context)
                    if (clip == null) status = "Le presse-papiers ne contient pas de texte."
                    else form = form.withText(clip, ItemSource.CLIPBOARD)
                }) { Text("Coller") }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(if (isNew) "Abandonner cette entrée ?" else "Abandonner les modifications ?") },
            confirmButton = { TextButton(onClose) { Text("Abandonner") } },
            dismissButton = { TextButton({ confirmDiscard = false }) { Text("Continuer") } },
        )
    }
}

@Composable
private fun People(
    form: EntryForm, people: List<PersonEntity>, feed: List<FeedEntry>, editedId: Long?, zone: ZoneId,
    onChange: (EntryForm) -> Unit,
) {
    val roles = remember(form.title, form.details, form.people, people) { form.roles(people) }
    if (form.kind == EntryKind.EVENT || form.kind == EntryKind.DEPARTURE) {
        if (roles.isNotEmpty()) {
            Text(
                "Un ${form.kind.label.lowercase()} ne se partage pas encore. Choisis Action pour garder les personnes.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    val at = form.millis(zone)?.takeIf { form.time != null }
    val warnings = if (at == null) emptyList() else clashes(feed, editedId, at, roles.keys).map { (id, entry) ->
        "${people.first { it.id == id }.name} a déjà « ${entry.title} » à ${timeLabel(entry.at!!, zone)}."
    }
    PeopleField(
        people, roles, form.shared, warnings,
        onRole = { id, role -> onChange(form.copy(people = form.people + (id to role))) },
        onShared = { onChange(form.copy(shared = it)) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(form: EntryForm, today: LocalDate, zone: ZoneId, onChange: (EntryForm) -> Unit) {
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val optional = form.kind == EntryKind.NOTE || form.kind == EntryKind.ACTION || form.kind == EntryKind.MEAL

    Field(if (form.kind == EntryKind.ACTION) "Échéance" else "Date") {
        OutlinedButton({ pickDate = true }) { Text(form.date?.let { dayLabel(it, today) } ?: "Choisir une date") }
        // Un repas a un jour, pas d'heure.
        if (form.kind != EntryKind.MEAL && (form.date != null || !optional)) {
            OutlinedButton({ pickTime = true }) { Text(form.time?.toString() ?: "Choisir l'heure") }
        }
        if (optional && form.date != null) {
            TextButton({ onChange(form.withDate(null).copy(time = null)) }) { Text("Retirer") }
        }
    }

    if (pickDate) {
        // Le sélecteur compte les jours en UTC.
        val state = rememberDatePickerState((form.date ?: today).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton({
                    pickDate = false
                    state.selectedDateMillis?.let {
                        onChange(form.withDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()))
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ pickDate = false }) { Text("Annuler") } },
        ) { DatePicker(state) }
    }
    if (pickTime) {
        val initial = form.time ?: LocalTime.now(zone).plusHours(1).withMinute(0)
        val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton({
                    pickTime = false
                    onChange(form.copy(date = form.date ?: today, time = LocalTime.of(state.hour, state.minute)))
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ pickTime = false }) { Text("Annuler") } },
            text = { TimePicker(state) },
        )
    }
}
