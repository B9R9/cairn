package dev.cairn.agent.domains.items

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.vault.FakeVault
import dev.cairn.agent.shared.vault.VaultNotConfigured
import java.time.LocalDateTime
import java.time.ZoneId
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
class ItemRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).allowMainThreadQueries().build()
    private val vault = FakeVault()
    private val index = IndexVaultNotes(vault, db.vaultFtsDao())
    private val capture = CaptureQuickNote(vault, index) { LocalDateTime.of(2026, 12, 24, 10, 0, 0) }
    private val items = ItemRepository(db, vault, index, capture) { 1_000 }
    private val path = "00 - Inbox/2026-12-24_100000 - Cairn.md"

    @After fun close() = db.close()

    private suspend fun all() = items.observeAll().first()

    @Test fun `une note est ecrite dans le vault, une action reste locale`() = runTest {
        items.create(NewItem(ItemKind.NOTE, "Idée", "Un détail"))
        items.create(NewItem(ItemKind.ACTION, "Appeler Paul"))

        assertTrue(vault.files.getValue(path).second.endsWith("\nIdée\n\nUn détail\n"))
        assertEquals(1, vault.files.size)
        items.sync()
        assertEquals(2, all().size)
    }

    @Test fun `sans vault la note est gardee puis ecrite des qu'il est accessible`() = runTest {
        vault.failure = VaultNotConfigured()
        items.create(NewItem(ItemKind.NOTE, "Idée"))
        assertNotNull(items.sync())
        assertNull(all().single().docUri)

        vault.failure = null
        assertNull(items.sync())

        assertEquals(path, all().single().docUri)
        assertEquals(1, vault.files.size)
    }

    @Test fun `modifier une note garde son frontmatter`() = runTest {
        val id = items.create(NewItem(ItemKind.NOTE, "Avant"))
        val header = vault.files.getValue(path).second.substringBefore("Avant")

        assertNull(items.update(db.itemDao().byId(id)!!.copy(title = "Après", details = "Suite", importance = Importance.HIGH)))

        assertEquals(header + "Après\n\nSuite\n", vault.files.getValue(path).second)
        items.sync()
        assertEquals("Après", all().single().title)
        assertEquals(Importance.HIGH, all().single().importance)
    }

    @Test fun `une note changee dans Obsidian n'est pas ecrasee, puis est reprise`() = runTest {
        val id = items.create(NewItem(ItemKind.NOTE, "Avant"))
        val opened = db.itemDao().byId(id)!!
        vault.files[path] = 9L to "---\ntags: [cairn]\n---\n\nDepuis Obsidian\n"

        assertNotNull(items.update(opened.copy(title = "Depuis Cairn")))
        assertTrue(vault.files.getValue(path).second.contains("Depuis Obsidian"))

        items.sync()
        assertEquals("Depuis Obsidian", all().single().title)
    }

    @Test fun `une note deplacee dans Obsidian garde son item`() = runTest {
        val id = items.create(NewItem(ItemKind.NOTE, "Idée", importance = Importance.HIGH))
        val moved = "04 - Références/" + path.substringAfter('/')
        vault.files[moved] = vault.files.remove(path)!!

        items.sync()

        val item = all().single()
        assertEquals(id, item.id)
        assertEquals(moved, item.docUri)
        assertEquals(Importance.HIGH, item.importance)
    }

    @Test fun `supprimer une note retire le fichier et garde ses actions`() = runTest {
        val id = items.createWithChildren(
            NewItem(ItemKind.NOTE, "Séance", source = ItemSource.BRAINSTORM),
            listOf(NewItem(ItemKind.ACTION, "Appeler Paul"), NewItem(ItemKind.ACTION, "Réserver")),
        )
        assertEquals(2, all().count { it.parentId == id })

        assertNull(items.delete(id))

        assertTrue(vault.files.isEmpty())
        assertEquals(listOf(null, null), all().map { it.parentId })
    }

    /** 1 000 ms : le jeudi 1er janvier 1970. */
    private val monday = LocalDateTime.of(1970, 1, 5, 9, 0)
    private fun millis(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private suspend fun weekly() = items.create(
        NewItem(ItemKind.ACTION, "Poubelles", dueAt = millis(monday), dueHasTime = true, repeat = "FREQ=WEEKLY;BYDAY=MO"),
    )

    @Test fun `cocher une action repetee cree seulement la suivante`() = runTest {
        val id = weekly()

        assertEquals(millis(monday.plusWeeks(1)), items.setDone(id, true))
        assertNull(items.setDone(id, true))

        val open = all().single { !it.done }
        assertEquals("Poubelles" to millis(monday.plusWeeks(1)), open.title to open.dueAt)
        assertEquals(2, all().size)
    }

    @Test fun `decocher retire la suivante, qui revient en cochant a nouveau`() = runTest {
        val id = weekly()
        items.setDone(id, true)

        items.setDone(id, false)
        assertEquals(id, all().single().id)

        items.setDone(id, true)
        assertEquals(2, all().size)
    }

    @Test fun `decocher une ancienne fois ne double pas la repetition`() = runTest {
        val id = weekly()
        items.setDone(id, true)
        items.setDone(all().single { !it.done }.id, true)

        items.setDone(id, false)
        assertNull(items.setDone(id, true))

        assertEquals(1, all().count { !it.done })
    }

    @Test fun `une action simple cochee n'a pas de suite`() = runTest {
        val id = items.create(NewItem(ItemKind.ACTION, "Appeler Paul"))
        assertNull(items.setDone(id, true))
        assertTrue(all().single().done)
    }

    @Test fun `une suppression refusee par le vault garde l'item`() = runTest {
        val id = items.create(NewItem(ItemKind.NOTE, "Idée"))
        vault.failure = VaultNotConfigured()

        assertNotNull(items.delete(id))
        assertEquals(1, all().size)
    }

    @Test fun `les notes cairn existantes sont reprises une seule fois`() = runTest {
        vault.files[path] = 1L to "---\ntags: [cairn]\n---\n\nLigne un\nLigne deux\n"
        vault.files["perso.md"] = 1L to "Note personnelle"

        items.sync()
        items.sync()

        val item = all().single()
        assertEquals("Ligne un" to "Ligne deux", item.title to item.details)
    }
}
