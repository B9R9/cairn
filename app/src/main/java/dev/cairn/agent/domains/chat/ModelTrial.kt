package dev.cairn.agent.domains.chat

import android.net.Uri
import android.util.Log
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.shared.llm.LocalLlm
import dev.cairn.agent.shared.llm.ModelFile
import java.util.Locale
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Une phrase lue par les règles et par le LLM. [seconds] : temps de réponse du LLM, chargement non compris. */
internal data class TrialResult(val phrase: String, val rules: String, val model: String, val seconds: Double)

internal data class TrialState(
    /** Taille du modèle présent sur le téléphone, ou null. */
    val modelBytes: Long? = null,
    val importing: Boolean = false,
    val progress: Float? = null,
    /** Ce que fait le LLM en ce moment, ou null. */
    val running: String? = null,
    val gpu: Boolean = false,
    val loadSeconds: Double? = null,
    val results: List<TrialResult> = emptyList(),
    val problem: String? = null,
)

/** Compare le LLM aux règles, sans rien enregistrer ni toucher au chat. Ne s'utilise que depuis le thread principal. */
internal class ModelTrial(
    private val model: ModelFile, private val llm: LocalLlm,
    private val understand: Understand = Understand(), private val read: ReadModelReply = ReadModelReply(),
    // Survit à l'écran : une copie de 2,6 Go ne doit pas repartir de zéro après une rotation.
    private val scope: CoroutineScope = MainScope(),
) {
    private val _state = MutableStateFlow(TrialState())
    val state: StateFlow<TrialState> = _state.asStateFlow()
    private var job: Job? = null

    /** Le modèle a pu être déposé par câble entre-temps. */
    fun refresh() = _state.update { it.copy(modelBytes = model.file.takeIf { file -> file.exists() }?.length()) }

    fun import(source: Uri) = work({ it.copy(importing = true, progress = null) }, "Import impossible") {
        llm.release()
        model.import(source) { progress -> _state.update { it.copy(progress = progress) } }
    }

    fun deleteModel() = work({ it.copy(running = "Suppression") }, "Suppression impossible") {
        llm.release()
        withContext(Dispatchers.IO) { model.delete() }
        _state.update { it.copy(loadSeconds = null) }
    }

    fun useGpu(gpu: Boolean) = _state.update { if (it.running == null) it.copy(gpu = gpu, loadSeconds = null) else it }

    fun compare(phrases: List<String>) = work({ it.copy(running = "Chargement du modèle") }, "Le modèle n'a pas pu répondre") {
        val start = TimeSource.Monotonic.markNow()
        llm.load(model.file, state.value.gpu)
        // Déjà chargé : le premier temps mesuré reste le bon.
        _state.update { it.copy(loadSeconds = it.loadSeconds ?: start.seconds()) }
        phrases.map { it.trim() }.filter { it.isNotEmpty() }.forEach { phrase ->
            _state.update { it.copy(running = "Lecture de « $phrase »") }
            val asked = TimeSource.Monotonic.markNow()
            val reply = llm.reply(model.file, state.value.gpu, MODEL_INSTRUCTIONS, phrase)
            val seconds = asked.seconds()
            val rules = understand.understand(phrase, ItemSource.MANUAL, KitchenState())
            val result = TrialResult(phrase, show(rules), read.read(reply)?.let(::show) ?: "Réponse inutilisable : ${reply.trim()}", seconds)
            _state.update { it.copy(results = listOf(result) + it.results.filter { old -> old.phrase != phrase }) }
        }
    }

    fun stop() {
        job?.cancel()
        llm.interrupt()
    }

    /** En quittant l'écran : le modèle ne garde pas la mémoire du téléphone. Une copie en cours continue. */
    fun leave() {
        if (state.value.importing) return
        val last = job
        llm.interrupt()
        scope.launch {
            last?.cancelAndJoin()
            llm.release()
            _state.update { it.copy(loadSeconds = null) }
        }
    }

    private fun work(begin: (TrialState) -> TrialState, failure: String, block: suspend () -> Unit) {
        if (state.value.running != null || state.value.importing) return
        _state.update { begin(it).copy(problem = null) }
        job = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Le moteur natif signale aussi ses pannes par des erreurs, pas seulement des exceptions.
                Log.w("Cairn", failure, e)
                _state.update { it.copy(problem = "$failure : ${e.message ?: e.javaClass.simpleName}") }
            } finally {
                refresh()
                _state.update { it.copy(running = null, importing = false, progress = null) }
            }
        }
    }
}

private fun TimeSource.Monotonic.ValueTimeMark.seconds() = elapsedNow().inWholeMilliseconds / 1000.0

private fun show(found: Understood) =
    (found.forms.map { "${it.kind.label} : ${formLine(it)}" } + found.questions.map { "Question" }).joinToString("\n").ifEmpty { "Rien à garder" }

internal fun secondsLabel(seconds: Double) = String.format(Locale.FRENCH, "%.1f s", seconds)

internal fun trialText(state: TrialState) = "Essai du modèle local (${if (state.gpu) "puce graphique" else "processeur"})" +
    state.loadSeconds?.let { ", chargé en ${secondsLabel(it)}" }.orEmpty() + "\n\n" +
    state.results.joinToString("\n\n") { "« ${it.phrase} »\nRègles :\n${it.rules}\nModèle, ${secondsLabel(it.seconds)} :\n${it.model}" }

/** Des tournures que les règles risquent de mal lire. */
internal val TRIAL_PHRASES = listOf(
    "La voiture fait un bruit bizarre, ce serait bien que quelqu'un y jette un œil avant vendredi",
    "Léa m'a demandé si on pouvait garder son chat samedi, j'ai dit oui",
    "On est à sec côté café et le frigo est tristement vide de beurre",
    "Maman arrive à la gare mardi à 18h, faut que quelqu'un soit là",
    "Le code du portail a changé, c'est 4512 maintenant",
    "Pour être à l'heure au concert demain il faudrait décoller vers 19h",
)
