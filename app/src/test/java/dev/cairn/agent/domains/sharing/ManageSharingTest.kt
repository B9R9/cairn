package dev.cairn.agent.domains.sharing

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.domains.departure.ManageDepartures
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.items.ItemRepository
import dev.cairn.agent.domains.items.NewItem
import dev.cairn.agent.domains.items.SaveEntry
import dev.cairn.agent.domains.items.buildFeed
import dev.cairn.agent.domains.items.todaySections
import dev.cairn.agent.domains.sharing.PersonRole.CONCERNED
import dev.cairn.agent.domains.sharing.PersonRole.NEEDED
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.vault.FakeVault
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ManageSharingTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).allowMainThreadQueries().build()
    private val vault = FakeVault()
    private val index = IndexVaultNotes(vault, db.vaultFtsDao())
    private val items = ItemRepository(db, vault, index, CaptureQuickNote(vault, index)) { 1_000 }
    private val sharing = ManageSharing(db.sharingDao(), items)
    private val save = SaveEntry(items, db.pendingActionDao(), ManageDepartures(context, db), sharing)
    private val zone = ZoneOffset.UTC
    private val day = LocalDate.of(2026, 12, 26)

    @After fun close() = db.close()

    private suspend fun feed() =
        buildFeed(items.observeAll().first(), emptyList(), emptyList(), emptyList(), sharing.people.first(), sharing.links.first())
            .filterIsInstance<FeedEntry.Own>()

    private suspend fun lea(): PersonEntity {
        sharing.savePerson(PersonEntity(name = "Léa"))
        return sharing.people.first().single { it.name == "Léa" }
    }

    private suspend fun titles() = todaySections(feed(), day, zone, day.atStartOfDay(zone).toInstant().toEpochMilli()).associate { s -> s.title to s.entries.map { it.title } }

    @Test fun `un nom vide ou deja pris est refuse`() = runTest {
        lea()
        assertNotNull(sharing.savePerson(PersonEntity(name = "  ")))
        assertNotNull(sharing.savePerson(PersonEntity(name = "lea")))
        assertEquals(1, sharing.people.first().size)
    }

    @Test fun `un item prive n'est jamais visible, un item partage ne montre pas sa note d'origine`() = runTest {
        val lea = lea()
        val note = items.createWithChildren(
            NewItem(ItemKind.NOTE, "Cadeau pour Léa", "secret"),
            listOf(NewItem(ItemKind.ACTION, "Réserver le resto", shared = true)),
        )
        sharing.setPeople(note, mapOf(lea.id to CONCERNED), askAgain = false)

        val seen = sharedItems(items.observeAll().first(), sharing.links.first())

        assertEquals(listOf("Réserver le resto"), seen.map { it.title })
        assertTrue("secret" !in seen.toString() && "Cadeau" !in seen.toString())
    }

    @Test fun `une reponse est gardee, sauf si la date change ou si l'item redevient prive`() = runTest {
        val lea = lea()
        val form = EntryForm(EntryKind.ACTION, "Léa prend le dessert", date = day, shared = true)
        save.save(form, null, null, zone, form.roles(listOf(lea)))
        suspend fun edit(change: (EntryForm) -> EntryForm) {
            val entry = feed().single()
            val next = change(EntryForm.of(entry, zone, listOf(lea))!!)
            save.save(next, entry, null, zone, next.roles(listOf(lea)))
        }
        suspend fun accept() = sharing.respond(feed().single().item.id, lea.id, Response.ACCEPTED)
        suspend fun labels() = feed().single().sharingLabels

        assertEquals(listOf("Léa n'a pas répondu"), labels())
        accept()
        edit { it.copy(details = "au chocolat") }
        assertEquals(listOf("Léa accepte"), labels())
        edit { it.copy(date = day.plusDays(1)) }
        assertEquals(listOf("Léa n'a pas répondu"), labels())
        accept()
        edit { it.copy(shared = false) }
        assertEquals(listOf("Il faut Léa"), labels())
        edit { it.copy(shared = true) }
        assertEquals(listOf("Léa n'a pas répondu"), labels())
    }

    @Test fun `un item recu attend ma reponse, puis suit celle-ci`() = runTest {
        sharing.receive(lea(), NewItem(ItemKind.ACTION, "Garder le chat", dueAt = day.atStartOfDay(zone).toInstant().toEpochMilli()), NEEDED)
        val entry = feed().single()
        assertEquals("Léa", entry.author)
        assertTrue(entry.item.shared)
        assertEquals(mapOf("On t'attend" to listOf("Garder le chat")), titles())

        sharing.respond(entry.item.id, ME, Response.ACCEPTED)
        assertEquals(mapOf("À faire" to listOf("Garder le chat")), titles())

        sharing.respond(entry.item.id, ME, Response.DECLINED)
        assertTrue(titles().isEmpty())
        assertTrue(feed().single().declinedByMe)
    }

    @Test fun `un refus remonte dans Aujourd'hui`() = runTest {
        val lea = lea()
        val form = EntryForm(EntryKind.ACTION, "Léa prend le dessert", shared = true)
        save.save(form, null, null, zone, form.roles(listOf(lea)))
        sharing.respond(feed().single().item.id, lea.id, Response.DECLINED)
        assertEquals(listOf("Léa prend le dessert"), titles()["À revoir"])
    }

    @Test fun `supprimer un item efface ses liens, retirer une personne garde ses items`() = runTest {
        val lea = lea()
        sharing.receive(lea, NewItem(ItemKind.ACTION, "Garder le chat"), NEEDED)
        val mine = items.create(NewItem(ItemKind.ACTION, "À moi"))
        sharing.setPeople(mine, mapOf(lea.id to NEEDED), askAgain = false)

        items.delete(mine)
        assertEquals(1, sharing.links.first().size)

        sharing.deletePerson(lea.id)
        assertTrue(sharing.links.first().isEmpty())
        assertNull(feed().single().item.authorId)
    }
}
