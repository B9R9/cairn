package dev.cairn.agent.domains.kitchen

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Section(val label: String, val hint: String) {
    WEEK("Semaine", "Croque-monsieur, ou Quiche : 4 œufs, 20 cl de crème"),
    IDEAS("Idées", ""),
    RECIPES("Recettes", "Cherche : poulet courgette"),
    LIST("Liste", "6 pommes, 1 kg de farine"),
    PANTRY("Placard", "3 œufs, 1 l de lait, plus de beurre"),
}

/** Coursy : les repas de la famille, la liste de courses qui en découle et ce qu'il y a à la maison. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KitchenScreen(
    kitchen: ManageKitchen,
    receipts: ReadReceipt,
    /** Une séance de brainstorming occupe déjà le micro. */
    microphoneBusy: () -> Boolean,
    toast: (String) -> Unit,
) {
    val context = LocalContext.current
    val state by kitchen.state.collectAsState()
    val message by kitchen.message.collectAsState()
    var section by rememberSaveable { mutableStateOf(Section.WEEK) }
    var openMeal by rememberSaveable { mutableStateOf<Long?>(null) }
    var slot by remember { mutableStateOf<Slot?>(null) }
    var fromStock by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var dictating by rememberSaveable { mutableStateOf(false) }
    val sections = rememberSaveableStateHolder()
    val receipt by kitchen.receipt.collectAsState()
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun read(uri: Uri) {
        reading = true
        scope.launch {
            try {
                kitchen.readReceipt(receipts.rows(uri))
            } finally {
                receipts.forgetPhoto()
                reading = false
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) read(receipts.newPhoto()) else receipts.forgetPhoto()
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(::read) }
    val photos = ReceiptPhotos(
        reading,
        take = {
            runCatching { camera.launch(receipts.newPhoto()) }.onFailure { toast("Aucun appareil photo sur ce téléphone.") }
        },
        pick = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
    )

    fun save(uri: Uri) = scope.launch {
        val text = kitchen.backup()
        kitchen.backedUp(withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
        })
    }
    fun restore(uri: Uri) = scope.launch {
        kitchen.restore(withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()
        })
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let(::save) }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::restore) }
    val backup = BackupFiles(
        save = { runCatching { saver.launch("coursy-${LocalDate.now()}.json") }.onFailure { toast("Aucune app pour choisir un dossier.") } },
        // Certains gestionnaires de fichiers ne reconnaissent pas le JSON.
        restore = { runCatching { opener.launch(arrayOf("*/*")) }.onFailure { toast("Aucune app pour choisir un fichier.") } },
    )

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
            onText = { heard -> text = listOf(text.trim(), heard).filter { it.isNotEmpty() }.joinToString(if (section == Section.RECIPES) " " else ", "); dictating = false },
            onWrite = { dictating = false },
            onClose = { dictating = false },
        )
        return
    }

    receipt?.let {
        ReceiptReview(it, kitchen, Modifier.fillMaxSize().imePadding())
        return
    }

    fun send() {
        val done = when (section) {
            Section.WEEK -> kitchen.addRecipe(text)
            // La recherche suit déjà ce qui est écrit.
            Section.IDEAS, Section.RECIPES -> false
            Section.LIST -> kitchen.addExtras(text)
            Section.PANTRY -> kitchen.takeStock(text)
        }
        if (done) text = ""
    }

    fun go(next: Section) {
        // Une recherche n'est pas un article à ajouter, et l'inverse.
        if (section != next && Section.RECIPES in listOf(section, next)) text = ""
        if (next != Section.RECIPES) { slot = null; fromStock = false }
        section = next
    }

    state.planned.find { it.id == openMeal }?.let { meal ->
        Column(Modifier.fillMaxSize().imePadding()) {
            MealPage(meal, state, kitchen, LocalDate.now(), Modifier.weight(1f)) { openMeal = null }
            message?.let { MessageCard(it, state, kitchen) }
        }
        return
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        PrimaryTabRow(section.ordinal) {
            Section.entries.forEach { entry ->
                // Sans les marges habituelles : cinq onglets tiennent sur un téléphone.
                Tab(section == entry, { go(entry); kitchen.dismiss() }) {
                    Text(entry.label, Modifier.padding(vertical = 14.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            sections.SaveableStateProvider(section.name) {
                when (section) {
                    Section.WEEK -> WeekSection(
                        state, kitchen, LocalDate.now(), onOpen = { openMeal = it.id; kitchen.dismiss() },
                        onChoose = { day, moment -> go(Section.RECIPES); slot = Slot(day, moment) }, onIdeas = { go(Section.IDEAS) }, backup = backup,
                    )
                    Section.IDEAS -> IdeasSection(state, kitchen) { go(Section.WEEK) }
                    Section.RECIPES -> RecipesSection(
                        state, kitchen, text, slot, fromStock, { fromStock = it }, onForget = { slot = null }, onPlanned = { go(Section.WEEK) },
                    )
                    Section.LIST -> ListSection(state, kitchen, photos, toast)
                    Section.PANTRY -> PantrySection(state, kitchen, photos) { go(Section.RECIPES); fromStock = true }
                }
            }
        }
        message?.let { MessageCard(it, state, kitchen) }
        if (section != Section.IDEAS) Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                text, { text = it }, Modifier.weight(1f).semantics { contentDescription = if (section == Section.RECIPES) "Chercher une recette" else "Ajouter : ${section.label}" },
                placeholder = { Text(section.hint) }, maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            IconButton(::dictate) { Icon(painterResource(R.drawable.ic_brainstorm_mic), "Dicter") }
            if (section != Section.RECIPES) FilledIconButton(::send, enabled = text.isNotBlank()) { Icon(Icons.AutoMirrored.Filled.Send, "Envoyer") }
        }
    }
}

/** Ce que la liste et le placard proposent pour lire un ticket. */
internal class ReceiptPhotos(val reading: Boolean, val take: () -> Unit, val pick: () -> Unit)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReceiptButtons(photos: ReceiptPhotos) {
    if (photos.reading) return Quiet("Lecture du ticket…")
    FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
        OutlinedButton(photos.take) { Text("Photographier le ticket") }
        TextButton(photos.pick) { Text("Choisir une photo") }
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
