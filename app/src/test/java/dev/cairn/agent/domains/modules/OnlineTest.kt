package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.Repeat
import dev.cairn.agent.domains.items.RepeatUnit
import dev.cairn.agent.domains.notifications.NotificationRules
import dev.cairn.agent.domains.notifications.Received
import dev.cairn.agent.domains.weather.City
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val EVENTS = """{"meta":{"next":null},"data":[
{"name":{"fi":"Uudenvuoden konsertti","en":"New Year <b>concert</b>"},"start_time":"2027-01-01T17:00:00Z","end_time":"2027-01-01T19:00:00Z","event_status":"EventScheduled",
 "location":{"name":{"fi":"Musiikkitalo"}},"offers":[{"is_free":true,"price":null}],"info_url":{"fi":"https://example.org/a"}},
{"name":{"fi":"Valokuvanäyttely"},"start_time":"2026-11-01T22:00:00Z","end_time":"2027-01-05T22:00:00Z","location":{"name":{"fi":"HAM"}},"offers":[{"is_free":false,"price":{"fi":"12 €"}}],"info_url":{"fi":"javascript:alert(1)"}},
{"name":{"fi":"Peruttu"},"start_time":"2027-01-02T17:00:00Z","end_time":null,"event_status":"EventCancelled","location":null,"offers":[],"info_url":null},
{"name":null,"start_time":null}]}"""

/** Ce que les apps lisent en ligne, et l'enregistrement des fiches. Aucun test n'appelle Internet. */
@RunWith(RobolectricTestRunner::class)
class OnlineTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val helsinki = City("Helsinki", "Uusimaa, Finlande", 60.16952, 24.93545)
    private fun view(online: Map<MiniApp, Online> = emptyMap(), city: City? = helsinki, vararg cards: Card) = ModuleView(cards.toList(), today.atTime(12, 0), city = city, online = online)

    @Test fun `les fiches survivent a l'enregistrement`() {
        val card = Card(
            "papiers.vehicule", "Contrôle technique", mapOf("vehicule" to "voiture"), today, Repeat(RepeatUnit.YEAR), "note", "a.jpg", true, 4, 5,
        )
        val bare = Card("sport.seance", "Course", id = 6)
        val state = ModuleState(setOf(MiniApp.PAPERS), listOf(card, bare))
        assertEquals(state, ModuleStore.decode(ModuleStore.encode(state)))
        val form = EntryForm.of(card, ItemSource.VOICE)
        assertEquals(form, EntryForm.fromStrings(form.toStrings()))
        assertEquals(MiniApp.PAPERS, form.app)
    }

    @Test fun `les reglages de notifications survivent a l'enregistrement`() {
        val rules = NotificationRules(setOf(MiniApp.SPORT), true, received = listOf(Received(today.atTime(9, 0), MiniApp.PAPERS, "Passeport", "", 4)))
        assertEquals(rules, NotificationRules.fromJson(rules.toJson()))
    }

    @Test fun `un agenda en ligne devient des idees de sortie`() {
        val (concert, expo) = readEvents(EVENTS, today).also { assertEquals(2, it.size) }
        assertEquals("New Year concert", concert.card.title)
        assertEquals(LocalDate.of(2027, 1, 1), concert.card.due)
        assertEquals("À 19 h\nhttps://example.org/a", concert.card.notes)
        assertEquals(listOf("Demain à 19 h · Musiikkitalo · gratuit"), concert.lines)
        // Déjà commencée : la date utile est la fin, et minuit veut dire la veille.
        assertEquals(LocalDate.of(2027, 1, 5), expo.card.due)
        assertEquals("HAM", expo.card["ou"])
        assertNull(expo.link)
    }

    @Test fun `la recherche ne part qu'avec la ville, arrondie`() {
        assertTrue(OutingsModule.highlights(view(city = null)).none { h -> h.actions.any { it.does is Does.Search } })
        assertTrue(OutingsModule.highlights(view(city = City("Lyon", "", 45.76, 4.84))).none { h -> h.actions.any { it.does is Does.Search } })
        val url = eventsAsk(Theme.MUSEUMS, helsinki, today).urls.single()
        assertTrue(url, url.startsWith("https://api.hel.fi/") && "dwithin_origin=24.9,60.2&" in url && "start=2026-12-31&end=2027-01-14" in url)
    }

    @Test fun `une recherche montre ses resultats, sans ce qu'on a deja garde`() = runBlocking {
        val search = SearchOnline { EVENTS }
        search.search(eventsAsk(Theme.CONCERTS, helsinki, today))
        val kept = search.state.value[MiniApp.OUTINGS]!!.finds!![0].card.copy(id = 1)
        assertEquals(listOf("New Year concert", "Valokuvanäyttely"), view(search.state.value).found(MiniApp.OUTINGS).map { it.title })
        assertEquals(listOf("Valokuvanäyttely"), view(search.state.value, helsinki, kept).found(MiniApp.OUTINGS).map { it.title })
    }

    @Test fun `sans reseau, la recherche le dit et ne tombe pas`() = runBlocking {
        val search = SearchOnline { throw IOException("hors ligne") }
        search.search(booksAsk("Fred Vargas"))
        assertTrue(search.state.value[MiniApp.LIBRARY]!!.failed)
        assertTrue(view(search.state.value).found(MiniApp.LIBRARY).single().lines.single().startsWith("Pas de réponse"))
    }

    @Test fun `les nouvelles saisons, les plus suivies d'abord`() {
        fun episode(name: String, season: Int, number: Int, weight: Int) =
            """{"season":$season,"number":$number,"_embedded":{"show":{"name":"$name","weight":$weight,"language":"French","url":"https://www.tvmaze.com/shows/1","webChannel":{"name":"Netflix"}}}}"""
        val day = "[${episode("Petite", 1, 1, 10)},${episode("Grande", 3, 1, 90)},${episode("Milieu", 1, 4, 99)}]"
        val finds = seriesAsk(today).read(listOf(day, "[]"))
        assertEquals(listOf("Grande", "Petite"), finds.map { it.card.title })
        assertEquals(listOf("Saison 3 · Netflix · en français"), finds[0].lines)
    }

    @Test fun `les livres d'un auteur`() {
        val book = readBooks("""{"docs":[{"key":"/works/OL1W","title":"Pars vite et reviens tard","author_name":["Fred Vargas"],"first_publish_year":2001},{"key":"/works/OL2W","title":"Pars vite et reviens tard"}]}""", "Fred Vargas").single()
        assertEquals("À lire", book.card["etat"])
        assertEquals(listOf("Fred Vargas, 2001"), book.lines)
        assertFalse("\"" in booksAsk("Fred \"Vargas\"").urls.single())
    }
}
