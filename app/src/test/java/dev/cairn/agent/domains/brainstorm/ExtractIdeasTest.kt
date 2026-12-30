package dev.cairn.agent.domains.brainstorm

import dev.cairn.agent.domains.items.ItemKind
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractIdeasTest {
    private val zone = ZoneId.of("Europe/Paris")

    /** Jeudi 24 décembre 2026, 10 h. */
    private val clock = Clock.fixed(LocalDateTime.of(2026, 12, 24, 10, 0).atZone(zone).toInstant(), zone)
    private val extract = ExtractIdeas(clock)

    private fun one(speech: String): Idea = extract.extract(speech).ideas.single()
    private fun millis(day: Int, hour: Int = 0, minute: Int = 0) =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test fun `une obligation devient une action sans sa tournure`() {
        val idea = one("euh donc il faut appeler Paul")
        assertEquals(ItemKind.ACTION, idea.kind)
        assertEquals("Appeler Paul", idea.title)
        assertNull(idea.dueAt)
    }

    @Test fun `les variantes d'obligation sont reconnues`() {
        assertEquals("Réserve le gîte", one("il faut qu'on réserve le gîte").title)
        assertEquals("Acheter du pain", one("faut acheter du pain").title)
        assertEquals("Fermer le garage", one("il ne faut pas oublier de fermer le garage").title)
        assertEquals("Prendre les bidons", one("il faut penser à prendre les bidons").title)
        assertEquals("Écrire à Léa", one("n'oublie pas d'écrire à Léa").title)
        assertEquals("Rappeler le garage", one("je dois rappeler le garage").title)
    }

    @Test fun `une suggestion devient une note`() {
        val idea = one("on pourrait faire une sortie dans le Vercors")
        assertEquals(ItemKind.NOTE, idea.kind)
        assertEquals("Faire une sortie dans le Vercors", idea.title)
        assertEquals("Et si on partait à vélo", one("et si on partait à vélo ?").title)
    }

    @Test fun `plusieurs idées sans ponctuation sont séparées`() {
        val ideas = extract.extract("il faut appeler Paul et il faut acheter du pain et puis on pourrait inviter Léa").ideas
        assertEquals(listOf("Appeler Paul", "Acheter du pain", "Inviter Léa"), ideas.map { it.title })
        assertEquals(listOf(ItemKind.ACTION, ItemKind.ACTION, ItemKind.NOTE), ideas.map { it.kind })
    }

    @Test fun `la date et l'heure donnent une échéance`() {
        val withTime = one("demain il faut appeler le dentiste à 14 heures 30")
        assertEquals(millis(25, 14, 30), withTime.dueAt)
        assertTrue(withTime.dueHasTime)

        val dayOnly = one("il faut appeler Paul samedi")
        assertEquals(millis(26), dayOnly.dueAt)
        assertFalse(dayOnly.dueHasTime)
    }

    @Test fun `une heure déjà passée vise le lendemain`() {
        assertEquals(millis(25, 8), one("il faut appeler Paul à 8h").dueAt)
    }

    @Test fun `une durée n'est pas une échéance`() {
        assertNull(one("il faut courir pendant 2 heures").dueAt)
        assertNull(one("il faut courir pendant 45 min").dueAt)
    }

    @Test fun `un rendez-vous daté sans tournure devient une action`() {
        val idea = one("rendez-vous chez le dentiste demain à 9h")
        assertEquals(ItemKind.ACTION, idea.kind)
        assertEquals(millis(25, 9), idea.dueAt)
    }

    @Test fun `le passé, la négation et la question ne créent pas d'action`() {
        for (speech in listOf(
            "hier à 14h j'ai vu Paul",
            "il ne faut pas acheter ce vélo",
            "est-ce qu'il faut appeler Paul ?",
            "je dois dire que c'est beau",
        )) {
            val result = extract.extract(speech)
            assertEquals(speech, emptyList<Idea>(), result.ideas)
            assertEquals(speech, 1, result.others.size)
        }
    }

    @Test fun `passer n'est pas une négation`() {
        assertEquals("Passer chez Léa", one("je dois passer chez Léa").title)
        assertEquals("Passer au garage", one("il faut passer au garage").title)
    }

    @Test fun `une phrase ordinaire est gardée à part`() {
        val result = extract.extract("le film était vraiment très long. Il faut rendre le livre")
        assertEquals(listOf("Le film était vraiment très long"), result.others)
        assertEquals(listOf("Rendre le livre"), result.ideas.map { it.title })
    }

    @Test fun `l'importance est repérée`() {
        val urgent = one("il faut absolument payer la facture")
        assertTrue(urgent.important)
        assertEquals("Payer la facture", urgent.title)
        assertFalse(one("il faut payer la facture").important)
    }

    @Test fun `un titre long est coupé et la phrase entière est conservée`() {
        val speech = "il faut " + "préparer le grand voyage ".repeat(8).trim()
        val idea = one(speech)
        assertTrue(idea.title.length <= 80)
        assertTrue(idea.title.endsWith("…"))
        assertTrue(idea.details.length > 150)
    }

    @Test fun `une heure impossible ne fait pas échouer l'écoute`() {
        assertNull(one("il faut tenir 48h").dueAt)
    }

    @Test fun `le silence et les hésitations ne donnent rien`() {
        for (speech in listOf("", "   ", "euh", "euh donc voilà", "il faut")) {
            assertEquals(Extraction(emptyList(), emptyList()), extract.extract(speech))
        }
    }
}
