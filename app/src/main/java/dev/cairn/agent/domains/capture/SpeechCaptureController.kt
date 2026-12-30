package dev.cairn.agent.domains.capture

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dev.cairn.agent.shared.ui.PresenceState

/** Dictée en français. À utiliser sur le thread principal ; appeler [release] quand l'écran disparaît. */
class SpeechCaptureController(
    private val context: Context,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit,
    private val onStopped: (error: String?) -> Unit,
    private val onPresence: (PresenceState) -> Unit = {},
    /** Niveau sonore, de 0 à 1. */
    private val onLevel: (Float) -> Unit = {},
) {
    private var recognizer: SpeechRecognizer? = null

    /** Nécessite la permission RECORD_AUDIO. */
    fun start() {
        release()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onStopped("Aucun service de dictée sur ce téléphone.")
            return
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also {
            it.setRecognitionListener(listener)
            it.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-FR")
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    // Sans ce réglage, la voix peut partir en ligne même si le français est installé sur le téléphone.
                    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            )
        }
    }

    fun stop() {
        recognizer?.stopListening()
    }

    fun release() {
        recognizer?.destroy()
        recognizer = null
    }

    private fun Bundle?.text() =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private val listener = object : RecognitionListener {
        override fun onPartialResults(partialResults: Bundle?) {
            partialResults.text().takeIf { it.isNotBlank() }?.let(onPartial)
        }

        override fun onResults(results: Bundle?) {
            val text = results.text()
            release()
            onStopped(if (text.isBlank()) "Rien entendu." else null)
            if (text.isNotBlank()) onFinal(text)
        }

        override fun onError(error: Int) {
            release()
            onStopped(
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Rien entendu."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Dictée : pas de réseau."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Autorisation du micro refusée."
                    else -> "Dictée interrompue (code $error)."
                }
            )
        }

        override fun onReadyForSpeech(params: Bundle?) = onPresence(PresenceState.LISTENING)
        override fun onBeginningOfSpeech() = onPresence(PresenceState.SPEAKING)

        /** Android donne environ -2 dB pour un silence et 10 dB pour une voix proche. */
        override fun onRmsChanged(rmsdB: Float) = onLevel(((rmsdB + 2f) / 12f).coerceIn(0f, 1f))

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
