package dev.cairn.agent.shared.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingCairnTest {
    @Test fun `la voix eclaire les pierres et envoie des ondes autour`() {
        fun total(voice: Float, points: List<Pair<Float, Float>>) =
            points.sumOf { (x, y) -> cairnLight(x, y, time = 1f, energy = 1f, voice = voice).toDouble() }
        val stones = listOf(0f to 0.56f, 0.2f to 0.56f, -0.3f to 0.56f)
        val around = (0..20).map { 0.75f to (it / 20f - 0.6f) }

        assertTrue(total(0.9f, stones) > total(0f, stones))
        assertEquals(0.0, total(0f, around), 0.0)
        assertTrue(total(0.9f, around) > 0)
    }

    @Test fun `la lumiere reste entre 0 et 1`() {
        for (step in 0 until 200) {
            val light = cairnLight(step % 20 / 10f - 1, step / 100f - 1, time = step / 7f, energy = 1f, voice = 1f)
            assertTrue(light in 0f..1f)
        }
    }
}
