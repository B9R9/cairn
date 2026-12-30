package dev.cairn.agent.shared.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SunTest {
    private val helsinki = Place(60.17, 24.97)
    private fun at(utc: String) = skyAt(Instant.parse(utc), helsinki)

    /** Le 30 décembre 2026 à Helsinki : lever vers 9 h 24, coucher vers 15 h 20, heure locale. */
    @Test fun `le soleil se leve et se couche a la bonne heure en hiver`() {
        assertFalse(at("2026-12-30T07:15:00Z").sunUp)
        assertTrue(at("2026-12-30T07:33:00Z").sunUp)
        assertTrue(at("2026-12-30T13:12:00Z").sunUp)
        assertFalse(at("2026-12-30T13:30:00Z").sunUp)
        assertEquals(6.6f, at("2026-12-30T10:22:00Z").altitude, 0.4f)
    }

    @Test fun `le soleil traverse le ciel de gauche a droite, puis la lune`() {
        assertTrue(at("2026-12-30T07:35:00Z").course < 0.05f)
        assertEquals(0.5f, at("2026-12-30T10:22:00Z").course, 0.02f)
        assertTrue(at("2026-12-30T13:10:00Z").course > 0.95f)
        assertTrue(at("2026-12-30T13:35:00Z").course < 0.05f)
        assertEquals(0.5f, at("2026-12-30T22:22:00Z").course, 0.02f)
        assertTrue(at("2026-12-31T07:10:00Z").course > 0.95f)
    }

    @Test fun `la nuit vient apres le coucher, et une nuit d'ete reste courte`() {
        assertFalse(at("2026-12-30T13:35:00Z").night)
        assertTrue(at("2026-12-30T20:15:00Z").night)
        assertFalse(at("2027-06-21T19:30:00Z").night)
        assertTrue(at("2027-06-21T22:20:00Z").night)
    }

    @Test fun `au pole, le jour ou la nuit sans fin ne casse rien`() {
        for (day in listOf("2026-12-21", "2027-06-21")) for (hour in 0..23) {
            val sky = skyAt(Instant.parse("${day}T${hour.toString().padStart(2, '0')}:00:00Z"), Place(78.2, 15.6))
            assertTrue(sky.course in 0f..1f)
            assertEquals(day.endsWith("06-21"), sky.sunUp)
        }
    }

    @Test fun `le titre reste lisible sur le ciel a toute heure et par tous les temps`() {
        fun contrast(a: Color, b: Color): Float {
            val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
            return (light + 0.05f) / (dark + 0.05f)
        }
        for (step in -200..400) {
            val sky = Sky(step / 10f, 0.5f)
            val text = if (sky.night) Color(0xFFF4EAF5) else Color(0xFF3A1B45)
            for (mood in SkyMood.entries) assertTrue("à ${sky.altitude}°, $mood", contrast(skyColors(sky, mood).top, text) >= 4.5f)
        }
    }
}
