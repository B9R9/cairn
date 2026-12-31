package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.home.DEMO_HOME
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.EntryKind.ACTION
import dev.cairn.agent.domains.items.EntryKind.DEPARTURE
import dev.cairn.agent.domains.items.EntryKind.EVENT
import dev.cairn.agent.domains.items.EntryKind.MEAL
import dev.cairn.agent.domains.items.EntryKind.NOTE
import dev.cairn.agent.domains.items.EntryKind.SHOPPING
import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenState
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnderstandTest {
    private val zone = ZoneId.of("Europe/Helsinki")

    /** Mercredi 30 décembre 2026, 17 h. */
    private val now = LocalDateTime.of(2026, 12, 30, 17, 0)
    private val today = now.toLocalDate()
    private val understand = Understand(Clock.fixed(now.atZone(zone).toInstant(), zone))

    private fun read(text: String, awaiting: EntryForm? = null) =
        understand.understand(text, ItemSource.MANUAL, KitchenState(), awaiting, DEMO_HOME)
    private fun one(text: String) = read(text).forms.single()
    private fun kinds(text: String): List<Pair<EntryKind, String>> = read(text).forms.map { it.kind to it.title }

    @Test fun `un verbe ou une obligation donne une action, sans la date dans le titre`() {
        assertEquals(listOf(ACTION to "Appeler Paul"), kinds("appeler Paul"))
        val call = one("Il faut que je pense à appeler Paul demain à 14 h")
        assertEquals(ACTION to "Appeler Paul", call.kind to call.title)
        assertEquals(today.plusDays(1) to LocalTime.of(14, 0), call.date to call.time)
        assertEquals("Passer chez Léa", one("je dois passer demain chez Léa").title)
        assertEquals(Importance.HIGH, one("Il faut absolument payer la facture").importance)
    }

    @Test fun `un moment precis donne un rendez-vous`() {
        val dentist = one("Dentiste vendredi à 14h30")
        assertEquals(EVENT to "Dentiste", dentist.kind to dentist.title)
        assertEquals(LocalDate.of(2027, 1, 1) to LocalTime.of(14, 30), dentist.date to dentist.time)
        assertFalse(dentist.incomplete)
        assertEquals(EVENT, one("Dîner avec Paul samedi à 19h").kind)
    }

    @Test fun `plusieurs demandes dans un message sont separees`() {
        assertEquals(
            listOf(SHOPPING to "Il faut acheter du pain", ACTION to "Appeler Paul"),
            kinds("Il faut acheter du pain et appeler Paul"),
        )
        assertEquals(
            listOf(ACTION to "Appeler le garage", ACTION to "Réserver le gîte", ACTION to "Écrire à Léa"),
            kinds("appeler le garage, réserver le gîte et écrire à Léa"),
        )
        assertEquals(listOf(EVENT, MEAL, ACTION), kinds("Dentiste demain à 9h. Lasagnes samedi. Je dois rappeler Marc").map { it.first })
    }

    @Test fun `les courses et les repas vont dans Coursy`() {
        assertEquals(SHOPPING, one("il faut du lait et 6 œufs").kind)
        val meal = one("lasagnes samedi")
        assertEquals(MEAL to LocalDate.of(2027, 1, 2), meal.kind to meal.date)
        val list = one("Liste de courses :\nlait\npain")
        assertEquals(SHOPPING to "lait\npain", list.kind to list.details)
    }

    @Test fun `un depart garde sa checklist, et demande l'heure si elle manque`() {
        val ready = one("départ gravel demain à 8h30")
        assertEquals(DEPARTURE to LocalTime.of(8, 30), ready.kind to ready.time)
        assertFalse(ready.checklist == EntryForm().checklist)
        val open = one("je pars au travail demain")
        assertTrue(open.incomplete)
        assertEquals(today.plusDays(1), open.date)
    }

    @Test fun `la reponse complete le rendez-vous en attente`() {
        val open = one("rdv dentiste demain")
        assertEquals(EVENT to "Rdv dentiste", open.kind to open.title)
        assertTrue(open.incomplete)
        for (answer in listOf("à 14h30", "14h30", "14 heures 30", "vers 14:30")) {
            val reply = read(answer, open)
            assertTrue(answer, reply.completes)
            assertEquals(answer, open.copy(time = LocalTime.of(14, 30)), reply.forms.single())
        }
        assertEquals(LocalTime.of(9, 0), read("9", open).forms.single().time)

        val dateless = one("rdv dentiste")
        assertNull(dateless.date)
        val day = read("vendredi", dateless).forms.single()
        assertEquals(LocalDate.of(2027, 1, 1) to null, day.date to day.time)
        // 9 h est déjà passé : c'est demain.
        assertEquals(today.plusDays(1), read("9h", dateless).forms.single().date)
        assertTrue(read("laisse tomber", open).cancels)
    }

    @Test fun `un autre message ne complete pas le rendez-vous en attente`() {
        val open = one("rdv dentiste demain")
        val other = read("il faut appeler Paul", open)
        assertFalse(other.completes)
        assertEquals("Appeler Paul", other.forms.single().title)
    }

    @Test fun `une question ne cree rien`() {
        fun asked(text: String) = read(text).also { assertEquals(text, emptyList<EntryForm>(), it.forms) }.questions.single()
        val tomorrow = today.plusDays(1)
        assertEquals(Question.Agenda(tomorrow, tomorrow), asked("Qu'est-ce que j'ai demain ?"))
        assertEquals(Question.Agenda(today, today), asked("j'ai quoi de prévu aujourd'hui"))
        assertEquals(Question.Agenda(today, today.plusDays(6)), asked("Mon programme de la semaine"))
        assertEquals(Question.Agenda(LocalDate.of(2027, 1, 2), LocalDate.of(2027, 1, 3)), asked("quoi de prévu ce week-end ?"))
        assertEquals(Question.Meals, asked("On mange quoi ce soir ?"))
        assertEquals(Question.Shopping, asked("Qu'est-ce qu'il faut acheter ?"))
        assertEquals(Question.Unknown, asked("Quel temps fait-il ?"))
    }

    @Test fun `le reste devient une seule note`() {
        val note = one("Le film était très long. La salle était froide.")
        assertEquals(NOTE to "Le film était très long", note.kind to note.title)
        assertEquals("La salle était froide", note.details)
        assertEquals(listOf(NOTE to "Le code du portail est 4512"), kinds("note que le code du portail est 4512"))
        assertEquals(NOTE, one("hier soir on a vu Paul").kind)
        assertEquals(NOTE, one("Et si on partait à vélo ?").kind)
    }

    @Test fun `une app peut etre nommee`() {
        assertEquals(listOf(NOTE to "Le wifi est cairn2026"), kinds("ajoute une note : le wifi est cairn2026"))
        assertEquals(listOf(SHOPPING), kinds("Ajoute des courses : pommes, yaourts, café").map { it.first })
        assertEquals(listOf(ACTION to "Appeler Paul"), kinds("ajoute une tâche : appeler Paul"))
        assertEquals(listOf(EVENT to "Rendez-vous dentiste"), kinds("crée un rendez-vous dentiste jeudi à 10h"))
        for (empty in listOf("Ajoute une note", "ajoute des courses")) {
            assertEquals(empty, Understood(questions = listOf(Question.What)), read(empty))
        }
    }

    @Test fun `une demande polie n'est pas une question`() {
        assertEquals(SHOPPING, one("Tu peux ajouter du café à la liste ?").kind)
        assertEquals(listOf(ACTION to "Appeler Paul"), kinds("Peux-tu me rappeler d'appeler Paul demain ?"))
    }

    @Test fun `un delai ou un moment de la journee donne la date`() {
        val cake = one("rappelle-moi dans 20 minutes de sortir le gâteau")
        assertEquals(ACTION to "Sortir le gâteau", cake.kind to cake.title)
        assertEquals(today to LocalTime.of(17, 20), cake.date to cake.time)
        assertEquals(today to null, one("sortir les poubelles ce soir").let { it.date to it.time })
        assertEquals("Payer le loyer" to LocalDate.of(2027, 1, 5), one("payer le loyer avant le 5 janvier").let { it.title to it.date })
    }

    @Test fun `une politesse ne cree rien`() {
        for (text in listOf("Bonjour", "merci !", "ok", "Salut Cairn")) assertEquals(text, Understood(), read(text))
    }
}
