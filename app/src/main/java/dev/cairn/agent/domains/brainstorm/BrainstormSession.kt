package dev.cairn.agent.domains.brainstorm

import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.items.ItemRepository
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.NewItem
import dev.cairn.agent.domains.kitchen.ManageKitchen
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BrainstormPhase { STOPPED, STARTING, LISTENING, SAVING }

data class ProposedIdea(val id: Long, val idea: Idea, val selected: Boolean = true)

data class BrainstormState(
    val phase: BrainstormPhase = BrainstormPhase.STOPPED,
    /** Début de la séance en cours, ou null si rien n'a été commencé. */
    val startedAt: Long? = null,
    /** Phrase en train d'être dite, encore susceptible de changer. */
    val partial: String = "",
    val ideas: List<ProposedIdea> = emptyList(),
    val others: List<String> = emptyList(),
    val transcript: List<String> = emptyList(),
    /** Faux par défaut : la transcription contient aussi les paroles des autres. */
    val keepTranscript: Boolean = false,
    /** Le modèle de dictée français n'est pas installé sur le téléphone. */
    val modelMissing: Boolean = false,
    val message: String? = null,
) {
    val isActive get() = phase == BrainstormPhase.STARTING || phase == BrainstormPhase.LISTENING
    val hasContent get() = transcript.isNotEmpty() || ideas.isNotEmpty()
}

/**
 * Une séance : ce qui a été entendu et les items proposés. Rien n'est créé avant [save].
 * Partagée entre le service d'écoute et l'écran ; à utiliser sur le thread principal.
 */
class BrainstormSession(
    private val extractor: IdeaExtractor,
    private val store: BrainstormStore,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    private val _state = MutableStateFlow(store.load() ?: BrainstormState())
    val state: StateFlow<BrainstormState> = _state.asStateFlow()

    /** À part de [state] : il change plusieurs fois par seconde et ne sert qu'à l'animation. */
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private var nextId = (_state.value.ideas.maxOfOrNull { it.id } ?: 0) + 1

    /** Reprend la séance non enregistrée s'il y en a une. */
    fun begin() = _state.update {
        it.copy(
            phase = BrainstormPhase.STARTING, startedAt = it.startedAt ?: clock.millis(),
            message = null, modelMissing = false,
        )
    }

    fun onListening() = _state.update { if (it.isActive) it.copy(phase = BrainstormPhase.LISTENING) else it }

    fun onPartial(text: String) = _state.update { it.copy(partial = text) }

    fun onLevel(level: Float) {
        _level.value = level
    }

    fun onSegment(text: String) {
        val speech = text.trim()
        if (speech.isEmpty()) return
        val found = extractor.extract(speech)
        change { state ->
            val known = state.ideas.map { key(it.idea.title) }.toMutableSet()
            val fresh = found.ideas.filter { known.add(key(it.title)) }.map { ProposedIdea(nextId++, it) }
            state.copy(
                partial = "",
                transcript = state.transcript + speech,
                ideas = state.ideas + fresh,
                others = state.others + found.others,
            )
        }
    }

    fun onStopped(message: String? = null, modelMissing: Boolean = false) {
        _level.value = 0f
        // La phrase coupée par l'arrêt compte aussi.
        onSegment(_state.value.partial)
        change { it.copy(phase = BrainstormPhase.STOPPED, partial = "", message = message, modelMissing = modelMissing) }
    }

    fun setSelected(id: Long, selected: Boolean) = changeIdea(id) { it.copy(selected = selected) }

    fun edit(id: Long, idea: Idea) = changeIdea(id) { it.copy(idea = idea) }

    /** Une phrase non reconnue devient une note proposée. */
    fun promote(sentence: String) = change {
        if (sentence !in it.others) it
        else it.copy(
            others = it.others - sentence,
            ideas = it.ideas + ProposedIdea(nextId++, Idea(ItemKind.NOTE, sentence, details = "")),
        )
    }

    fun setKeepTranscript(keep: Boolean) = change { it.copy(keepTranscript = keep) }

    fun discard() {
        store.clear()
        _state.value = BrainstormState()
    }

    /** Crée les items cochés, tous ou aucun, range le reste dans Coursy, puis efface la séance. */
    suspend fun save(items: ItemRepository, kitchen: ManageKitchen? = null) {
        val current = _state.value
        if (current.phase != BrainstormPhase.STOPPED) return
        val picked = current.ideas.filter { it.selected && it.idea.title.isNotBlank() }.map { it.idea }
        val (forKitchen, forItems) = picked.partition { kitchen != null && it.kitchen != null }
        val chosen = forItems.map { it.toNewItem() }
        if (picked.isEmpty() && !current.keepTranscript) return
        _state.update { it.copy(phase = BrainstormPhase.SAVING, message = null) }
        try {
            if (current.keepTranscript) items.createWithChildren(transcriptNote(current), chosen)
            else items.createAll(chosen)
            forKitchen.forEach { idea ->
                val day = idea.dueAt?.let { Instant.ofEpochMilli(it).atZone(clock.zone).toLocalDate() }
                // Un texte devenu illisible pour Coursy reste une note.
                val problem = withContext(Dispatchers.Main.immediate) { kitchen!!.addNote(idea.kitchen!!, idea.title, day) }
                if (problem != null) items.create(idea.toNewItem())
            }
        } catch (e: Exception) {
            _state.update { it.copy(phase = BrainstormPhase.STOPPED) }
            if (e is CancellationException) throw e
            _state.update { it.copy(message = "Enregistrement impossible : ${e.message ?: e.javaClass.simpleName}") }
            return
        }
        discard()
        val count = when (picked.size) {
            0 -> "Transcription gardée."
            1 -> "1 item ajouté."
            else -> "${picked.size} items ajoutés."
        }
        _state.update { it.copy(message = count) }
    }

    private fun transcriptNote(state: BrainstormState): NewItem {
        val start = Instant.ofEpochMilli(state.startedAt ?: clock.millis()).atZone(clock.zone)
        return NewItem(
            kind = ItemKind.NOTE,
            title = "Brainstorming du ${TITLE_DATE.format(start)}",
            details = state.transcript.joinToString("\n"),
            source = ItemSource.BRAINSTORM,
        )
    }

    private fun changeIdea(id: Long, block: (ProposedIdea) -> ProposedIdea) =
        change { state -> state.copy(ideas = state.ideas.map { if (it.id == id) block(it) else it }) }

    /** Chaque changement est gardé sur le téléphone : une séance survit à la fermeture de l'app. */
    private fun change(block: (BrainstormState) -> BrainstormState) {
        _state.update(block)
        store.save(_state.value)
    }
}

private fun Idea.toNewItem() = NewItem(
    kind = kind,
    title = title,
    details = details,
    importance = if (important) Importance.HIGH else Importance.NORMAL,
    dueAt = dueAt,
    dueHasTime = dueHasTime,
    source = ItemSource.BRAINSTORM,
)

private fun key(title: String) = title.lowercase(Locale.FRENCH).trim()

private val TITLE_DATE = DateTimeFormatter.ofPattern("d MMMM yyyy 'à' HH'h'mm", Locale.FRENCH)
