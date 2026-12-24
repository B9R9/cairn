package dev.cairn.agent.domains.departure

import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParseDepartureTest {
    private val zone = ZoneId.of("Europe/Paris")
    // Mercredi 15 janvier 2025, 10:00
    private val clock = Clock.fixed(Instant.parse("2025-01-15T09:00:00Z"), zone)
    private val parse = ParseDeparture(ParseFrenchEvent(clock), clock)

    private fun ready(text: String) = (parse.parse(text) as ParsedDeparture.Ready).plan
    private fun millis(iso: String) = ZonedDateTime.parse("$iso[Europe/Paris]").toInstant().toEpochMilli()

    @Test fun `contexte, titre et heure sont deduits du texte`() {
        val plan = ready("départ gravel demain à 8h30")

        assertEquals("Départ gravel", plan.label)
        assertEquals(DepartureContext.GRAVEL, plan.contextType)
        assertEquals(millis("2025-01-16T08:30:00+01:00"), plan.departureTimeMillis)
        assertEquals(DepartureChecklists.defaults(DepartureContext.GRAVEL), DepartureChecklists.fromCsv(plan.checklistCsv))
    }

    @Test fun `une heure deja passee sans date vise le lendemain`() {
        assertEquals(millis("2025-01-16T08:00:00+01:00"), ready("départ à 8h").departureTimeMillis)
    }

    @Test fun `une heure passee aujourd'hui est refusee`() {
        assertTrue(parse.parse("départ aujourd'hui à 8h") is ParsedDeparture.Invalid)
    }

    @Test fun `sans heure valide le depart est refuse`() {
        assertTrue(parse.parse("départ demain") is ParsedDeparture.Invalid)
        assertTrue(parse.parse("départ demain à 25h") is ParsedDeparture.Invalid)
        assertTrue(parse.parse("") is ParsedDeparture.Invalid)
    }
}
