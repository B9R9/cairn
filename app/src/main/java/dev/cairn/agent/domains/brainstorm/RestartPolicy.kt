package dev.cairn.agent.domains.brainstorm

import android.speech.SpeechRecognizer

/** Décide quand relancer la reconnaissance vocale, qui s'arrête d'elle-même à chaque silence. */
internal class RestartPolicy {
    private var failures = 0

    fun onHeard() {
        failures = 0
    }

    /** Délai avant de relancer après [error] (null : fin normale), ou null s'il faut abandonner. */
    fun delayAfter(error: Int?): Long? = when (error) {
        null, SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SHORT_DELAY
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> null
        else -> if (++failures > MAX_FAILURES) null else SHORT_DELAY shl failures
    }
}

private const val SHORT_DELAY = 250L
private const val MAX_FAILURES = 5
