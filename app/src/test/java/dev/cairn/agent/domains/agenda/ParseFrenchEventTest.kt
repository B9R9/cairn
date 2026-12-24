package dev.cairn.agent.domains.agenda

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParseFrenchEventTest {

    private val parisZone = ZoneId.of("Europe/Paris")
    // Mercredi 15 janvier 2025, 10:00 heure de Paris
    private val fixedClock = Clock.fixed(
        Instant.parse("2025-01-15T09:00:00Z"), parisZone
    )
    private val parser = ParseFrenchEvent(fixedClock)

    @Test fun `aujourdhui avec heure`() {
        val result = parser.parse("RDV dentiste aujourd'hui à 14h30")
        assertNotNull(result)
        result!!
        assertEquals("RDV dentiste", result.title)
        assertTrue(result.startIso.contains("2025-01-15T14:30"))
        assertEquals(60L, result.durationMin)
        assertEquals(Confidence.FULL, result.confidence)
    }

    @Test fun `demain avec heure et lieu`() {
        val result = parser.parse("réunion demain à 9h chez Dr Martin")
        assertNotNull(result)
        result!!
        assertEquals("réunion", result.title)
        assertTrue(result.startIso.contains("2025-01-16T09:00"))
        assertEquals("Dr Martin", result.location)
    }

    @Test fun `apres-demain midi`() {
        val result = parser.parse("déjeuner après-demain midi")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2025-01-17T12:00"))
    }

    @Test fun `jour de la semaine nomme`() {
        // Nous sommes mercredi 15 jan 2025. "lundi" → lundi 20 jan 2025
        val result = parser.parse("point lundi à 10h")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2025-01-20T10:00"))
    }

    @Test fun `jour de la semaine deja passe resolu au suivant`() {
        // Nous sommes mercredi. "lundi" (déjà passé) → lundi suivant
        val result = parser.parse("rendez-vous lundi 14h")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2025-01-20T14:00"))
    }

    @Test fun `date explicite format jj mm`() {
        val result = parser.parse("examen 18/12 à 14h")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2025-12-18T14:00"))
    }

    @Test fun `date explicite mois en toutes lettres`() {
        val result = parser.parse("anniversaire 18 décembre à 20h")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2025-12-18T20:00"))
    }

    @Test fun `plage horaire de a`() {
        val result = parser.parse("réunion de 14h à 15h30 demain")
        assertNotNull(result)
        result!!
        assertEquals(90L, result.durationMin)
        assertTrue(result.startIso.contains("2025-01-16T14:00"))
    }

    @Test fun `duree pendant X min`() {
        val result = parser.parse("appel pendant 45 min à 14h")
        assertNotNull(result)
        result!!
        assertEquals(45L, result.durationMin)
    }

    @Test fun `duree en heures distincte de l'heure de debut`() {
        val cases = mapOf(
            "gravel demain à 8h pendant 2h" to 120L,
            "gravel pendant 2h demain à 8h" to 120L,
            "gravel demain à 8h pendant 1h30" to 90L,
            "gravel demain à 8h pendant 2 heures" to 120L,
        )
        for ((text, minutes) in cases) {
            val result = parser.parse(text)!!
            assertEquals(text, minutes, result.durationMin)
            assertTrue(text, result.startIso.contains("2025-01-16T08:00"))
            assertEquals(text, "gravel", result.title)
        }
    }

    @Test fun `une heure impossible n'est pas une heure`() {
        assertEquals(Confidence.PARTIAL, parser.parse("rdv demain à 25h")!!.confidence)
        assertEquals(Confidence.PARTIAL, parser.parse("rdv demain à 12:75")!!.confidence)
    }

    @Test fun `sans heure confidence PARTIAL`() {
        val result = parser.parse("RDV dentiste demain")
        assertNotNull(result)
        result!!
        assertEquals(Confidence.PARTIAL, result.confidence)
    }

    @Test fun `texte vide retourne null`() {
        assertNull(parser.parse(""))
    }

    @Test fun `texte sans info temporelle retourne null`() {
        assertNull(parser.parse("simple note sans date"))
    }

    @Test fun `fin de mois 31 janvier vers 1er fevrier`() {
        val endOfMonthClock = Clock.fixed(
            Instant.parse("2025-01-31T09:00:00Z"), parisZone
        )
        val p = ParseFrenchEvent(endOfMonthClock)
        val result = p.parse("rdv demain à 10h")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2025-02-01T10:00"))
    }

    @Test fun `annee bissextile 29 fevrier`() {
        val leapClock = Clock.fixed(
            Instant.parse("2024-02-28T09:00:00Z"), parisZone
        )
        val p = ParseFrenchEvent(leapClock)
        val result = p.parse("examen 29/02 à 14h")
        assertNotNull(result)
        result!!
        assertTrue(result.startIso.contains("2024-02-29T14:00"))
    }

    @Test fun `une date au milieu de la phrase ne laisse pas d'espace avant la virgule`() {
        assertEquals("Dîner, Léa prend le dessert", parser.parse("Dîner demain à 19h, Léa prend le dessert")?.title)
    }
}
