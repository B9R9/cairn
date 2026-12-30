package dev.cairn.agent.domains.items

import dev.cairn.agent.domains.agenda.CalendarEventDraft
import dev.cairn.agent.domains.agenda.calendarEvent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedTest {
    private val zone = ZoneId.of("Europe/Helsinki")
    private val today = LocalDate.of(2026, 12, 24)
    private var nextId = 1L

    private fun at(day: Int, hour: Int = 12) =
        LocalDateTime.of(2026, 12, day, hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun item(
        title: String, kind: ItemKind = ItemKind.ACTION, due: Long? = null, created: Long = at(1),
        importance: Importance = Importance.NORMAL, done: Boolean = false, updated: Long = created, details: String = "",
    ) = FeedEntry.Own(
        ItemEntity(
            nextId++, kind, title, details, importance, due, due != null, done, createdAt = created, updatedAt = updated,
        )
    )

    private fun event(title: String, begin: Long, end: Long, allDay: Boolean = false) =
        FeedEntry.Event(calendarEvent(nextId++, title, begin, end, allDay, null, null, zone))

    private fun List<Section>.titles() = associate { it.title to it.entries.map(FeedEntry::title) }

    @Test fun `aujourd'hui met les actions en haut et ne repete rien`() {
        val feed = listOf(
            item("retard", due = at(22)),
            item("ce soir", due = at(24, 20)),
            item("urgent sans date", importance = Importance.HIGH),
            item("demain", due = at(25)),
            item("ancienne"),
            item("nouvelle idée", ItemKind.NOTE, created = at(24, 9)),
            item("finie", due = at(24), done = true, updated = at(24, 11)),
            item("finie hier", done = true, updated = at(23)),
            event("réunion", at(24, 14), at(24, 15)),
            event("autre jour", at(26, 14), at(26, 15)),
            FeedEntry.Proposal(1, CalendarEventDraft("dentiste", "2026-12-30T14:30:00+02:00", 60), at(24)),
        )

        assertEquals(
            linkedMapOf(
                "À valider" to listOf("dentiste"),
                "À faire" to listOf("urgent sans date", "retard", "ce soir"),
                "À venir" to listOf("réunion"),
                "Ajouté aujourd'hui" to listOf("nouvelle idée"),
                "Fait aujourd'hui" to listOf("finie"),
            ),
            todaySections(feed, today, zone, at(24)).titles(),
        )
    }

    @Test fun `aujourd'hui separe ce qui est en cours, a venir et passe`() {
        val feed = listOf(
            event("congé", at(24, 0), at(25, 0), allDay = true),
            event("ce matin", at(24, 9), at(24, 10)),
            event("dîner", at(24, 19), at(24, 21)),
            event("réunion", at(24, 14), at(24, 15)),
            item("appeler", due = at(24, 9)),
        )
        fun sections(hour: Int) = todaySections(feed, today, zone, at(24, hour))

        assertEquals(
            linkedMapOf(
                // L'heure d'une tâche peut passer : elle reste à faire.
                "À faire" to listOf("appeler"),
                "En ce moment" to listOf("congé"),
                "À venir" to listOf("réunion", "dîner"),
                "Passé" to listOf("ce matin"),
            ),
            sections(12).titles(),
        )
        assertEquals(listOf("congé", "réunion"), sections(14).titles()["En ce moment"])
        assertEquals(listOf("ce matin", "réunion", "dîner"), sections(21).titles()["Passé"])
        assertFalse("À venir" in sections(21).titles())

        val next = nextOf(sections(12))
        assertEquals("réunion", next?.title)
        assertEquals(listOf("dîner"), sections(12).without(next).titles()["À venir"])
        assertEquals(null, nextOf(sections(21)))
    }

    @Test fun `tri par date puis par importance`() {
        val feed = listOf(
            item("plus tard", due = at(28)),
            item("bientôt", due = at(25), importance = Importance.LOW),
            item("retard", due = at(20)),
            item("sans date", ItemKind.NOTE, importance = Importance.HIGH),
            item("note passée", ItemKind.NOTE, due = at(20)),
            item("finie", done = true),
            event("agenda", at(24), at(24, 13)),
        )

        assertEquals(
            mapOf(
                "En retard" to listOf("retard"), "À venir" to listOf("bientôt", "plus tard"),
                "Sans date" to listOf("sans date"), "Passé" to listOf("note passée"), "Terminé" to listOf("finie"),
            ),
            allSections(feed, FeedFilter.ALL, FeedSort.DATE, today, zone).titles(),
        )
        assertEquals(
            listOf("Haute", "Normale", "Basse", "Terminé"),
            allSections(feed, FeedFilter.ALL, FeedSort.IMPORTANCE, today, zone).map { it.title },
        )
        assertEquals(
            listOf("sans date", "note passée"),
            allSections(feed, FeedFilter.NOTES, FeedSort.DATE, today, zone).flatMap { it.entries }.map { it.title },
        )
    }

    @Test fun `un evenement sur la journee reste sur son jour, un evenement jusqu'a minuit aussi`() {
        val utcMidnight = 1_798_156_800_000L // 2026-12-25T00:00Z
        val feed = listOf(
            event("Noël", utcMidnight, utcMidnight + 86_400_000, allDay = true),
            event("soirée", at(24, 20), at(25, 0)),
        )

        assertEquals(listOf("soirée"), dayEntries(feed, today, zone).map { it.title })
        assertEquals(listOf("Noël"), dayEntries(feed, today.plusDays(1), zone).map { it.title })
        assertTrue(dayEntries(feed, today.plusDays(2), zone).isEmpty())
    }

    @Test fun `l'agenda en liste va d'aujourd'hui a la limite, jour par jour`() {
        val feed = listOf(
            event("plus tard", at(28), at(28, 13)), event("séjour", at(22), at(26)), event("matin", at(25, 9), at(25, 10)),
            item("appeler", due = at(25, 8)), item("en retard", due = at(20)), item("faite", due = at(25), done = true),
            item("sans date"), event("trop loin", at(30), at(30, 13)),
        )
        assertEquals(
            listOf(today to listOf("séjour"), today.plusDays(1) to listOf("appeler", "matin"), today.plusDays(4) to listOf("plus tard")),
            agendaDays(feed, today, today.plusDays(5), zone).map { (day, entries) -> day to entries.map { it.title } },
        )
    }

    @Test fun `un jour charge ne montre que trois taches, et tout ce qui a une heure`() {
        val tasks = (1..5).map { item("tâche $it", due = at(22), importance = if (it == 5) Importance.HIGH else Importance.NORMAL) }
        val timed = listOf(event("dentiste", at(24, 14), at(24, 15)), item("médicament", due = at(24, 20)))
        val section = Section("À faire", tasks + timed).calmed(today, zone)

        assertEquals(5, section.entries.size)
        assertEquals(2, section.waiting.size)
        assertTrue(section.entries.containsAll(timed + tasks.last()))
        assertTrue(Section("À faire", tasks.take(3)).calmed(today, zone).waiting.isEmpty())
    }

    @Test fun `la recherche ignore casse et accents`() {
        val entry = item("Réserver le Gîte", details = "près d'Évian")
        assertTrue(matches(entry, "gite evian "))
        assertFalse(matches(entry, "gite lyon"))
    }
}
