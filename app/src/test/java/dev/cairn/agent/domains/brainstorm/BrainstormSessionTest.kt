package dev.cairn.agent.domains.brainstorm

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.items.ItemRepository
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.kitchen.KitchenStore
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.kitchen.ManageKitchen
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.vault.FakeVault
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BrainstormSessionTest {
    @get:Rule val folder = TemporaryFolder()

    private val zone = ZoneId.of("Europe/Paris")
    private val clock = Clock.fixed(LocalDateTime.of(2026, 12, 24, 10, 0).atZone(zone).toInstant(), zone)
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), CairnDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val vault = FakeVault()
    private val index = IndexVaultNotes(vault, db.vaultFtsDao())
    private val items = ItemRepository(db, vault, index, CaptureQuickNote(vault, index))

    @After fun close() = db.close()

    private val file by lazy { File(folder.root, "brainstorm.json") }
    private fun session() = BrainstormSession(ExtractIdeas(clock), BrainstormStore(file), clock)
    private suspend fun saved() = items.observeAll().first()

    private fun BrainstormSession.hear(vararg speech: String) {
        begin()
        onListening()
        speech.forEach(::onSegment)
        onStopped()
    }

    @Test fun `les courses et les repas validés vont dans Coursy, le reste dans les items`() = runTest {
        val kitchen = ManageKitchen(KitchenStore(File(folder.root, "kitchen.json")))
        val session = session()
        session.hear("il faut acheter du lait", "il faut appeler Paul", "on n'a plus de beurre")
        assertEquals(listOf(KitchenTarget.LIST, null, KitchenTarget.LIST), session.state.value.ideas.map { it.idea.kitchen })
        assertTrue(kitchen.state.value.extras.isEmpty())

        session.save(items, kitchen)

        assertEquals(listOf("Appeler Paul"), saved().map { it.title })
        assertEquals(listOf("Lait", "Beurre"), kitchen.state.value.extras.map { it.name })
        assertEquals("3 items ajoutés.", session.state.value.message)
    }

    @Test fun `rien n'est créé avant la validation, puis seuls les items cochés le sont`() = runTest {
        val session = session()
        session.hear("il faut absolument appeler Paul demain à 14h", "on pourrait partir en Corse")
        assertTrue(saved().isEmpty())

        val corse = session.state.value.ideas.single { it.idea.kind == ItemKind.NOTE }
        session.setSelected(corse.id, false)
        session.save(items)

        val item = saved().single()
        assertEquals(ItemKind.ACTION, item.kind)
        assertEquals(Importance.HIGH, item.importance)
        assertEquals(ItemSource.BRAINSTORM, item.source)
        assertTrue(item.dueHasTime)
        assertNull(item.parentId)
        assertFalse(session.state.value.hasContent)
        assertFalse(file.exists())
    }

    @Test fun `la transcription gardée devient la note parente`() = runTest {
        val session = session()
        session.hear("il fait beau aujourd'hui à Grenoble", "il faut appeler Paul")
        session.setKeepTranscript(true)
        session.save(items)

        val note = saved().single { it.kind == ItemKind.NOTE }
        assertEquals("Brainstorming du 24 décembre 2026 à 10h00", note.title)
        assertEquals("il fait beau aujourd'hui à Grenoble\nil faut appeler Paul", note.details)
        assertEquals(note.id, saved().single { it.kind == ItemKind.ACTION }.parentId)
    }

    @Test fun `une idée répétée n'est proposée qu'une fois`() {
        val session = session()
        session.hear("il faut appeler Paul", "je dois appeler paul")
        assertEquals(1, session.state.value.ideas.size)
        assertEquals(2, session.state.value.transcript.size)
    }

    @Test fun `la phrase coupée par l'arrêt est gardée`() {
        val session = session()
        session.begin()
        session.onPartial("il faut acheter du pain")
        session.onStopped()
        assertEquals("Acheter du pain", session.state.value.ideas.single().idea.title)
        assertEquals("", session.state.value.partial)
    }

    @Test fun `une séance survit à la fermeture de l'app et peut continuer`() {
        session().hear("il faut appeler Paul samedi", "le film était vraiment très long")

        val restored = session()
        val state = restored.state.value
        assertEquals(BrainstormPhase.STOPPED, state.phase)
        assertEquals("Appeler Paul samedi", state.ideas.single().idea.title)
        assertEquals(1, state.others.size)
        assertEquals(clock.millis(), state.startedAt)

        restored.hear("il faut acheter du pain")
        assertEquals(2, restored.state.value.ideas.map { it.id }.toSet().size)
    }

    @Test fun `une séance illisible est ignorée`() {
        file.writeText("{")
        assertFalse(session().state.value.hasContent)
    }

    @Test fun `une autre phrase peut devenir une note`() {
        val session = session()
        session.hear("le film était vraiment très long")
        session.promote(session.state.value.others.single())
        assertEquals(ItemKind.NOTE, session.state.value.ideas.single().idea.kind)
        assertTrue(session.state.value.others.isEmpty())
    }

    @Test fun `abandonner efface tout`() = runTest {
        val session = session()
        session.hear("il faut appeler Paul")
        session.discard()
        assertFalse(session.state.value.hasContent)
        assertFalse(file.exists())
        assertTrue(saved().isEmpty())
    }

    @Test fun `rien n'est enregistré pendant l'écoute`() = runTest {
        val session = session()
        session.begin()
        session.onSegment("il faut appeler Paul")
        session.save(items)
        assertTrue(saved().isEmpty())
        assertTrue(session.state.value.isActive)
    }
}
