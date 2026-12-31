package dev.cairn.agent.domains.chat

import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import dev.cairn.agent.shared.llm.LocalLlm
import dev.cairn.agent.shared.llm.ModelFile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Le LLM relit une phrase dont les règles n'ont tiré qu'une note. La réponse des règles est déjà affichée :
 * sans modèle, ou s'il échoue, rien ne manque. Ne s'utilise que depuis le thread principal.
 */
internal class SecondReading(
    private val chat: ChatSession, private val model: ModelFile, private val llm: LocalLlm, private val prefs: SharedPreferences,
    private val lowMemory: () -> Boolean = { false }, private val read: ReadModelReply = ReadModelReply(),
    // Survit à l'écran : une rotation ne doit pas interrompre la relecture.
    private val scope: CoroutineScope = MainScope(), private val idle: Duration = 3.minutes,
) {
    private val _enabled = MutableStateFlow(prefs.getBoolean(KEY, true))
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _reading = MutableStateFlow<Long?>(null)
    /** Le message en cours de relecture. */
    val reading: StateFlow<Long?> = _reading.asStateFlow()

    private val turn = Mutex()
    private var rest: Job? = null

    fun enable(on: Boolean) {
        prefs.edit { putBoolean(KEY, on) }
        _enabled.value = on
    }

    fun consider(message: Long) {
        if (!enabled.value || chat.toReread(message) == null || !model.file.exists()) return
        scope.launch {
            turn.withLock {
                // La note a pu être ajoutée ou la conversation effacée pendant l'attente.
                val phrase = chat.toReread(message)
                if (phrase == null || lowMemory()) return@withLock
                rest?.cancel()
                _reading.value = message
                try {
                    val reply = llm.reply(model.file, false, MODEL_INSTRUCTIONS, phrase)
                    read.read(reply)?.let { chat.suggest(message, it.forms) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Le moteur natif signale aussi ses pannes par des erreurs, pas seulement des exceptions.
                    Log.w("Cairn", "Relecture impossible", e)
                } finally {
                    _reading.value = null
                    rest = scope.launch {
                        delay(idle)
                        llm.release()
                    }
                }
            }
        }
    }

    /** Android manque de mémoire, ou l'app est passée au second plan depuis un moment. */
    fun free() {
        scope.launch { llm.release() }
    }

    private companion object { const val KEY = "relire" }
}
