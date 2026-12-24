package dev.cairn.agent.domains.brainstorm

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RestartPolicyTest {
    private val policy = RestartPolicy()

    @Test fun `un silence relance l'écoute sans limite`() {
        repeat(200) { assertEquals(250L, policy.delayAfter(SpeechRecognizer.ERROR_NO_MATCH)) }
        assertEquals(250L, policy.delayAfter(null))
    }

    @Test fun `des pannes répétées espacent les relances puis arrêtent`() {
        val delays = List(6) { policy.delayAfter(SpeechRecognizer.ERROR_RECOGNIZER_BUSY) }
        assertEquals(listOf(500L, 1_000L, 2_000L, 4_000L, 8_000L, null), delays)
    }

    @Test fun `une phrase entendue remet le compteur à zéro`() {
        repeat(5) { policy.delayAfter(SpeechRecognizer.ERROR_CLIENT) }
        policy.onHeard()
        assertNotNull(policy.delayAfter(SpeechRecognizer.ERROR_CLIENT))
    }

    @Test fun `un micro refusé arrête tout de suite`() {
        assertNull(policy.delayAfter(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS))
    }
}
