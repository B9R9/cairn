package dev.cairn.agent.domains.kitchen

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.cairn.agent.R
import dev.cairn.agent.domains.items.VoiceScreen

private enum class Section(val label: String, val hint: String) {
    MEALS("Repas", "Quiche : 4 œufs, 20 cl de crème"),
    LIST("Liste", "6 pommes, 1 kg de farine"),
    PANTRY("Placard", "3 œufs, 1 l de lait, plus de beurre"),
}

/** Coursy : les repas de la famille, la liste de courses qui en découle et ce qu'il y a à la maison. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KitchenScreen(
    kitchen: ManageKitchen,
    /** Une séance de brainstorming occupe déjà le micro. */
    microphoneBusy: () -> Boolean,
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by kitchen.state.collectAsState()
    val message by kitchen.message.collectAsState()
    var section by rememberSaveable { mutableStateOf(Section.MEALS) }
    var moment by rememberSaveable { mutableStateOf(Moment.DINNER) }
    var text by rememberSaveable { mutableStateOf("") }
    var dictating by rememberSaveable { mutableStateOf(false) }
    val sections = rememberSaveableStateHolder()

    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        dictating = granted
        if (!granted) toast("Autorisation du micro refusée.")
    }
    fun dictate() = when {
        microphoneBusy() -> toast("Le micro sert déjà au brainstorming.")
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> dictating = true
        else -> microphone.launch(Manifest.permission.RECORD_AUDIO)
    }
    if (dictating) {
        // Le texte dicté reste modifiable avant d'être envoyé.
        VoiceScreen(
            onText = { heard -> text = listOf(text.trim(), heard).filter { it.isNotEmpty() }.joinToString(", "); dictating = false },
            onWrite = { dictating = false },
            onClose = { dictating = false },
        )
        return
    }

    fun send() {
        val done = when (section) {
            Section.MEALS -> kitchen.addRecipe(text, moment)
            Section.LIST -> kitchen.addExtras(text)
            Section.PANTRY -> kitchen.takeStock(text)
        }
        if (done) text = ""
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        PrimaryTabRow(section.ordinal) {
            Section.entries.forEach { entry ->
                Tab(section == entry, { section = entry; kitchen.dismiss() }, text = { Text(entry.label) })
            }
        }
        Column(Modifier.weight(1f)) {
            sections.SaveableStateProvider(section.name) {
                when (section) {
                    Section.MEALS -> MealsSection(state, kitchen, moment) { moment = it }
                    Section.LIST -> ListSection(state, kitchen, toast)
                    Section.PANTRY -> PantrySection(state, kitchen)
                }
            }
        }
        message?.let { MessageCard(it, state, kitchen) }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                text, { text = it }, Modifier.weight(1f).semantics { contentDescription = "Ajouter : ${section.label}" },
                placeholder = { Text(section.hint) }, maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            IconButton(::dictate) { Icon(painterResource(R.drawable.ic_brainstorm_mic), "Dicter") }
            FilledIconButton(::send, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Envoyer") }
        }
    }
}

@Composable
private fun MessageCard(message: KitchenMessage, state: KitchenState, kitchen: ManageKitchen) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp)) {
            Text(message.text, style = MaterialTheme.typography.bodyMedium)
            message.rate?.let { Stars(it, state.stars(it), kitchen::rate) }
            Row(Modifier.align(Alignment.End)) {
                if (message.undo != null) TextButton(kitchen::undo) { Text("Annuler") }
                TextButton(kitchen::dismiss) { Text("OK") }
            }
        }
    }
}

/** La note de la famille, sur 5. */
@Composable
internal fun Stars(meal: String, stars: Int, onRate: (String, Int) -> Unit) {
    Row {
        (1..5).forEach { value ->
            IconButton({ onRate(meal, value) }, Modifier.semantics { selected = value == stars }) {
                Icon(
                    Icons.Filled.Star, if (value == 1) "$meal : 1 étoile" else "$meal : $value étoiles",
                    tint = if (value <= stars) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

@Composable
internal fun Quiet(text: String) {
    Text(
        text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
