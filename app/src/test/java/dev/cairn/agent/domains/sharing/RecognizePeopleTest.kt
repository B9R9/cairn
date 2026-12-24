package dev.cairn.agent.domains.sharing

import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.ItemEntity
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.sharing.PersonRole.CONCERNED
import dev.cairn.agent.domains.sharing.PersonRole.NEEDED
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizePeopleTest {
    private val lea = PersonEntity(1, "Léa", "ma sœur, Lili")
    private val paul = PersonEntity(2, "Paul")
    private val known = listOf(lea, paul)

    private fun roles(text: String) = recognizePeople(text, known)

    @Test fun `la tournure donne le role`() {
        assertEquals(mapOf(1L to CONCERNED), roles("Dîner avec Léa samedi"))
        assertEquals(mapOf(1L to NEEDED), roles("Dîner samedi, Léa doit prendre le dessert"))
        assertEquals(mapOf(1L to NEEDED), roles("Demander à LEA pour le dessert"))
        assertEquals(mapOf(1L to NEEDED), roles("J'ai besoin de ma soeur demain"))
        assertEquals(mapOf(2L to NEEDED), roles("Il faut que Paul signe"))
        assertEquals(mapOf(1L to NEEDED, 2L to NEEDED), roles("Léa et Paul doivent réserver"))
        assertEquals(mapOf(1L to CONCERNED, 2L to NEEDED), roles("Avec Léa : Paul apporte le vin"))
    }

    @Test fun `un nom contenu dans un autre mot ne compte pas`() {
        assertTrue(roles("Appeler Paula au sujet de l'épaulette").isEmpty())
        assertTrue(roles("Acheter du pain").isEmpty())
    }

    @Test fun `un choix a la main passe avant la reconnaissance`() {
        val form = EntryForm(title = "Léa doit appeler Paul")
        assertEquals(mapOf(1L to NEEDED, 2L to CONCERNED), form.roles(known))
        assertEquals(mapOf(2L to NEEDED), form.copy(people = mapOf(1L to null, 2L to NEEDED)).roles(known))
    }

    private fun own(
        id: Long, title: String, at: Long? = null, shared: Boolean = true, people: List<Involved> = emptyList(),
    ) = FeedEntry.Own(
        ItemEntity(id, ItemKind.ACTION, title, dueAt = at, dueHasTime = at != null, createdAt = 1, updatedAt = 1, shared = shared),
        people = people,
    )

    @Test fun `une personne ecartee ne revient pas a la modification`() {
        val entry = own(1, "Léa doit appeler Paul", people = listOf(Involved(2, "Paul", NEEDED, Response.PENDING)))
        val form = EntryForm.of(entry, ZoneOffset.UTC, known)!!
        assertEquals(mapOf(2L to NEEDED), form.roles(known))
    }

    @Test fun `seul un item partage au meme moment est signale`() {
        val hour = 3_600_000L
        val withLea = listOf(Involved(1, "Léa", CONCERNED, Response.PENDING))
        val feed = listOf(
            own(1, "proche", 10 * hour, people = withLea),
            own(2, "privé", 10 * hour, shared = false, people = withLea),
            own(3, "loin", 20 * hour, people = withLea),
            own(4, "sans Léa", 10 * hour),
        )
        assertEquals(listOf("proche"), clashes(feed, null, 11 * hour, setOf(1L, 2L)).map { it.second.title })
        assertTrue(clashes(feed, 1, 11 * hour, setOf(1L)).isEmpty())
    }
}
