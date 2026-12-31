package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.Repeat
import dev.cairn.agent.domains.items.RepeatUnit
import dev.cairn.agent.domains.items.todaySections
import dev.cairn.agent.domains.notifications.NotificationRules
import dev.cairn.agent.domains.weather.Weather
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModulesTest {
    private val now = LocalDateTime.of(2026, 12, 30, 17, 0)
    private val today = now.toLocalDate()
    private fun view(vararg cards: Card, turn: Int = 0, weather: Weather? = null) = ModuleView(cards.toList(), now, turn, weather = weather)
    private fun answer(module: Module, question: String, vararg cards: Card) = ModuleReader(listOf(module), view(*cards)).answer(question)

    @Test fun `chaque app du catalogue a son module et des types uniques`() {
        assertEquals(MiniApp.CATALOGUE.toSet(), MODULES.map { it.app }.toSet())
        val ids = MODULES.flatMap { it.types }.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `aucun ecran ne tombe sans fiche`() = MODULES.forEach { it.highlights(view()) }

    @Test fun `une fiche du meme nom est completee`() {
        val known = Card("carnet.personne", "Léa", mapOf("gouts" to "le thé"), id = 1)
        val cards = PeopleModule.store(Card("carnet.personne", "léa").with("gouts" to "le vélo", "phone" to "0612345678"), listOf(known), today)
        assertEquals(1, cards.size)
        assertEquals("le thé, le vélo", cards[0]["gouts"])
        assertEquals("0612345678", cards[0]["phone"])
    }

    @Test fun `boire une bouteille la retire de la cave`() {
        val wine = Card("cave.bouteille", "Chablis", mapOf("nombre" to "2"), id = 1)
        val drunk = Card("cave.bu", "Chablis", mapOf("nombre" to "1"))
        val left = CellarModule.store(drunk, listOf(wine), today)
        assertEquals("1", left[0]["nombre"])
        assertTrue(CellarModule.store(drunk, left, today).isEmpty())
    }

    @Test fun `le livre de cocktails se lit et suit le bar`() {
        assertTrue(CellarModule.cocktails.size >= 40)
        val bar = arrayOf(Card("cave.bar", "Gin"), Card("cave.bar", "Tonic"), Card("cave.bar", "Citron"))
        val gin = CellarModule.cocktails.first { it.name == "Gin tonic" }
        assertEquals(emptyList<String>(), CellarModule.missing(gin, view(*bar)))
        assertTrue(answer(CellarModule, "Quel cocktail je peux faire ?", *bar)!!.contains("Gin tonic"))
        assertFalse(answer(CellarModule, "Un cocktail sans alcool ?", *bar)!!.contains("Gin tonic"))
    }

    @Test fun `la garde alterne d'une semaine a l'autre`() {
        val rhythm = CustodyModule.read(said("Les enfants sont chez moi cette semaine"))!!
        assertEquals(true, CustodyModule.atHome(today, view(rhythm)))
        assertEquals(true, CustodyModule.atHome(LocalDate.of(2027, 1, 3), view(rhythm)))
        assertEquals(false, CustodyModule.atHome(LocalDate.of(2027, 1, 4), view(rhythm)))
        assertEquals(true, CustodyModule.atHome(LocalDate.of(2027, 1, 11), view(rhythm)))
        assertEquals(LocalDate.of(2027, 1, 4) to false, CustodyModule.changes(view(rhythm), 1).first())
        assertNotNull(answer(CustodyModule, "Les enfants sont chez qui lundi ?", rhythm))
    }

    @Test fun `les depenses partagees s'equilibrent`() {
        val paid = Card("foyer.depense", "Restaurant", mapOf("montant" to "60", "payeur" to "Moi", "partage" to "Moi\nPaul"))
        assertEquals(mapOf("Moi" to 30.0, "Paul" to -30.0), HouseholdModule.balance(listOf(paid)))
        // Une dépense que je n'ai partagée avec personne ne compte pas.
        assertEquals(emptyMap<String, Double>(), HouseholdModule.balance(listOf(paid.with("partage" to ""))))
    }

    @Test fun `une corvee faite passe au suivant`() {
        val dishes = Card("foyer.tour", "Vaisselle", mapOf("tour" to "Paul\nLéa"), today, Repeat(RepeatUnit.DAY))
        val next = HouseholdModule.checked(dishes, today)
        assertEquals(today.plusDays(1), next.due)
        assertEquals(listOf("Léa", "Paul"), next.list("tour"))
    }

    @Test fun `la valise suit la duree et la saison`() {
        val summer = ProjectsModule.suitcase(Card("projets.voyage", "Rome", mapOf("retour" to "2027-07-16"), LocalDate.of(2027, 7, 12)), today)
        assertTrue("Maillot de bain" in summer && "5 hauts" in summer)
        assertTrue("Manteau" in ProjectsModule.suitcase(Card("projets.voyage", "Oslo", due = LocalDate.of(2027, 1, 12)), today))
    }

    @Test fun `une carte sue revient plus tard, une carte ratee demain`() {
        val card = Card("devoirs.carte", "7 × 8", mapOf("reponse" to "56"))
        val once = HomeworkModule.reviewed(card, true, today)
        assertEquals("2027-01-01", once["revoir"])
        assertEquals("2027-01-03", HomeworkModule.reviewed(once, true, today)["revoir"])
        assertEquals("2026-12-31", HomeworkModule.reviewed(once, false, today)["revoir"])
    }

    @Test fun `la bibliotheque propose le meme auteur sans repeter un livre lu`() {
        val read = Card("biblio.livre", "Dune", mapOf("auteur" to "Frank Herbert", "genre" to "Science-fiction", "note" to "5", "etat" to "Lu"))
        val ideas = LibraryModule.ideas(view(read)).map { it.first }
        assertFalse("Dune" in ideas)
        assertTrue("Fondation" in ideas)
        assertTrue(LibraryModule.ideas(view()).isEmpty())
    }

    @Test fun `la tenue suit le froid et la pluie`() {
        val clothes = listOf("t-shirt léger", "pull chaud", "jean", "manteau chaud", "parka imperméable", "bottes")
            .mapIndexed { i, name -> WardrobeModule.garment(name)!!.copy(id = i + 1L) }
        val cold = WardrobeModule.outfit(view(*clothes.toTypedArray()), -5, wet = true).map { it.title.lowercase() }
        assertTrue(cold.toString(), "parka imperméable" in cold && "pull" in cold && "bottes" in cold)
        val hot = WardrobeModule.outfit(view(*clothes.toTypedArray()), 27, wet = false).map { it.title.lowercase() }
        assertFalse(hot.toString(), "manteau" in hot || "pull" in hot)
    }

    @Test fun `la prochaine alarme est la plus proche`() {
        val medicine = Card("sante.medicament", "Sirop", mapOf("heures" to "08:00\n20:00", "fin" to "2026-12-31"), id = 1)
        val car = Card("papiers.vehicule", "Contrôle technique", due = LocalDate.of(2027, 5, 1), id = 2)
        val cards = listOf(medicine, car)
        assertEquals(today.atTime(20, 0) to listOf(medicine), nextAlarm(cards, now))
        assertEquals(today.plusDays(1).atTime(8, 0), nextAlarm(cards, today.atTime(20, 0))!!.first)
        // Le traitement fini, il reste le rappel de la voiture, à 9 h.
        val later = nextAlarm(cards, today.plusDays(1).atTime(20, 0))!!
        assertEquals(listOf(car), later.second)
        assertEquals(9, later.first.hour)
        assertTrue(later.first.toLocalDate() < car.due!!)
        assertNull(nextAlarm(listOf(car.copy(done = true)), now))
    }

    @Test fun `une echeance proche arrive dans Aujourd'hui, une lointaine non`() {
        val bin = Card("carnet.poubelle", "Poubelle jaune", due = today.plusDays(1), repeat = Repeat(RepeatUnit.WEEK), id = 1)
        val far = Card("papiers.document", "Passeport", due = today.plusYears(2), id = 2)
        val feed = reminders(listOf(bin, far), today, ZoneOffset.UTC)
        assertEquals(2, feed.size)
        val sections = todaySections(feed, today, ZoneOffset.UTC, now.toInstant(ZoneOffset.UTC).toEpochMilli())
        assertEquals(listOf("À ne pas oublier"), sections.map { it.title })
        assertEquals(listOf(bin), sections[0].entries.map { (it as FeedEntry.Reminder).card })
    }

    @Test fun `un anniversaire passe revient l'annee suivante`() {
        val birthday = Card("carnet.personne", "Léa", due = LocalDate.of(2026, 5, 12), repeat = YEARLY)
        assertEquals(LocalDate.of(2027, 5, 12), birthday.nextDue(today))
        assertTrue(answer(PeopleModule, "C'est quand l'anniversaire de Léa ?", birthday)!!.contains("12 mai"))
    }

    @Test fun `les questions trouvent leur reponse`() {
        fun has(expected: String, found: String?) = assertTrue("$expected dans $found", found?.contains(expected) == true)
        has("06 12", answer(PeopleModule, "C'est quoi le numéro de Léa ?", Card("carnet.personne", "Léa", mapOf("phone" to "06 12 34 56 78"))))
        has("vélo", answer(CoupleModule, "Quelle idée de cadeau pour Léa ?", Card("adeux.cadeau", "Un vélo bleu", mapOf("pour" to "Léa"))))
        has("Paul", answer(LibraryModule, "À qui j'ai prêté Dune ?", Card("biblio.livre", "Dune", mapOf("prete" to "Paul"))))
        has("Parasite", answer(ScreenModule, "Qu'est-ce qu'on regarde ce soir ?", Card("ecran.titre", "Parasite")))
        has("Exercice", answer(HomeworkModule, "Quels sont les devoirs ?", Card("devoirs.devoir", "Exercice 4")))
        assertNull(answer(ScreenModule, "Qu'est-ce que j'ai demain ?"))
    }

    private fun said(text: String) = Said(text, text, null, null, null, false, view())

    @Test fun `une app coupee ne previent plus, et les heures calmes repoussent sauf un medicament`() {
        val bins = Card("carnet.poubelle", "Poubelles", due = today.plusDays(1), id = 1)
        val pill = Card("sante.medicament", "Doliprane", mapOf("heures" to "20:00"), id = 2)
        val evening = NotificationRules(quiet = true, from = LocalTime.of(18, 0), until = LocalTime.of(7, 0))
        assertEquals(today.atTime(18, 30), nextAlarm(listOf(bins), now)!!.first)
        assertEquals(listOf(today.atTime(20, 0) to pill, today.plusDays(1).atTime(7, 0) to bins), upcoming(listOf(bins, pill), now, evening, 2))
        // Reprogrammé en pleine nuit : le rappel de la veille au soir est toujours attendu.
        assertEquals(today.plusDays(1).atTime(7, 0), nextAlarm(listOf(bins), today.plusDays(1).atTime(1, 0), evening)!!.first)
        assertNull(nextAlarm(listOf(bins), now, NotificationRules(muted = setOf(MiniApp.PEOPLE))))
    }
}
