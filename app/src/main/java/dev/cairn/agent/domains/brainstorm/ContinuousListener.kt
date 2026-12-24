package dev.cairn.agent.domains.brainstorm

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi

/**
 * Écoute en continu avec la reconnaissance vocale embarquée d'Android, relancée à chaque fin de phrase.
 * Uniquement sur le téléphone : si elle manque, l'écoute est refusée plutôt qu'envoyée à un serveur.
 * À utiliser sur le thread principal ; appeler [release] pour couper le micro.
 */
class ContinuousListener(private val context: Context, private val callbacks: Callbacks) {

    interface Callbacks {
        fun onListening()
        fun onPartial(text: String)
        fun onSegment(text: String)
        /** Niveau sonore entre 0 et 1, plusieurs fois par seconde. */
        fun onLevel(level: Float)
        fun onModelMissing()
        /** L'écoute s'est arrêtée d'elle-même. */
        fun onFailed(message: String)
    }

    private val handler = Handler(Looper.getMainLooper())
    private val policy = RestartPolicy()
    private var recognizer: SpeechRecognizer? = null
    private var language = DEFAULT_LANGUAGE
    private var lastHeard = 0L

    /** Nécessite la permission RECORD_AUDIO. */
    fun start() {
        release()
        lastHeard = SystemClock.elapsedRealtime()
        if (!isAvailable(context)) {
            callbacks.onFailed(
                "Ce téléphone ne propose pas de dictée embarquée. Cairn n'utilise pas de dictée en ligne pour ce mode."
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33) checkLanguage() else if (Build.VERSION.SDK_INT >= 31) listen()
    }

    fun release() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
    }

    @RequiresApi(33)
    private fun checkLanguage() {
        val checked = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer = it }
        checked.checkRecognitionSupport(recognitionIntent(language), context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (recognizer !== checked) return
                val installed = support.installedOnDeviceLanguages.french()
                when {
                    installed != null -> {
                        language = installed
                        listen()
                    }
                    (support.supportedOnDeviceLanguages + support.pendingOnDeviceLanguages).french() != null -> {
                        release()
                        callbacks.onModelMissing()
                    }
                    else -> fail("La dictée embarquée de ce téléphone ne connaît pas le français.")
                }
            }

            // Vérification non prise en charge : l'écoute elle-même dira si le français manque.
            override fun onError(error: Int) {
                if (recognizer === checked) listen()
            }
        })
    }

    @RequiresApi(31)
    private fun listen() {
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also {
            it.setRecognitionListener(Session(it))
            it.startListening(recognitionIntent(language))
        }
    }

    @RequiresApi(31)
    private fun restart(error: Int?) {
        if (SystemClock.elapsedRealtime() - lastHeard > MAX_SILENCE) {
            fail("Écoute arrêtée après 10 minutes de silence.")
            return
        }
        val delay = policy.delayAfter(error)
        if (delay == null) {
            fail(
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) "Autorisation du micro refusée."
                else "Écoute interrompue (code $error)."
            )
            return
        }
        recognizer?.destroy()
        recognizer = null
        handler.postDelayed({ listen() }, delay)
    }

    private fun fail(message: String) {
        release()
        callbacks.onFailed(message)
    }

    /** Un moteur remplacé peut encore envoyer des rappels en retard : ils sont ignorés. */
    @RequiresApi(31)
    private inner class Session(private val owner: SpeechRecognizer) : RecognitionListener {
        private val current get() = recognizer === owner

        /** Dernière hypothèse, gardée si la session se termine sans résultat final. */
        private var pending = ""

        override fun onReadyForSpeech(params: Bundle?) {
            if (current) callbacks.onListening()
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults.text()
            if (!current || text.isBlank()) return
            heard()
            pending = text
            callbacks.onPartial(text)
        }

        override fun onSegmentResults(segmentResults: Bundle) {
            if (current) commit(segmentResults.text())
        }

        override fun onEndOfSegmentedSession() = finish(null)

        override fun onResults(results: Bundle?) {
            if (!current) return
            commit(results.text())
            restart(null)
        }

        override fun onError(error: Int) {
            if (current && isModelMissing(error)) {
                release()
                callbacks.onModelMissing()
            } else {
                finish(error)
            }
        }

        private fun finish(error: Int?) {
            if (!current) return
            commit("")
            restart(error)
        }

        private fun commit(text: String) {
            val final = text.ifBlank { pending }
            pending = ""
            if (final.isBlank()) return
            heard()
            callbacks.onSegment(final)
        }

        private fun heard() {
            lastHeard = SystemClock.elapsedRealtime()
            policy.onHeard()
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            if (current) callbacks.onLevel(((rmsdB - QUIET_DB) / (LOUD_DB - QUIET_DB)).coerceIn(0f, 1f))
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        fun isAvailable(context: Context) =
            Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

        /** Demande à Android de télécharger le français. Seul moment où le réseau sert, et aucun son n'est envoyé. */
        fun downloadModel(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 33 || !isAvailable(context)) return false
            val downloader = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            downloader.triggerModelDownload(recognitionIntent(DEFAULT_LANGUAGE))
            // La demande part de façon asynchrone : détruire le moteur tout de suite l'annulerait.
            Handler(Looper.getMainLooper()).postDelayed({ downloader.destroy() }, DOWNLOAD_GRACE)
            return true
        }
    }
}

private fun isModelMissing(error: Int) =
    error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED

private fun recognitionIntent(language: String): Intent {
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    if (Build.VERSION.SDK_INT >= 33) {
        // Une session couvre plusieurs phrases : moins de relances, donc moins de mots perdus entre deux.
        // La durée doit être un Int : le service de Google ignore un Long.
        intent
            .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SESSION_SILENCE)
            .putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
    }
    return intent
}

private fun Bundle?.text() =
    this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

private fun List<String>.french(): String? =
    find { it.equals(DEFAULT_LANGUAGE, ignoreCase = true) } ?: find { it.startsWith("fr", ignoreCase = true) }

private const val DEFAULT_LANGUAGE = "fr-FR"
/** Plage habituelle du service de Google ; Android n'en garantit aucune. */
private const val QUIET_DB = -2f
private const val LOUD_DB = 10f
private const val SESSION_SILENCE = 30_000
private const val MAX_SILENCE = 10 * 60_000L
private const val DOWNLOAD_GRACE = 60_000L
