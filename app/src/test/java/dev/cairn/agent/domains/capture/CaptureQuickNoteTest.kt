package dev.cairn.agent.domains.capture

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.DeterministicRouter
import dev.cairn.agent.shared.vault.VaultGateway
import dev.cairn.agent.shared.vault.VaultNotConfigured
import dev.cairn.agent.shared.vault.VaultNote
import dev.cairn.agent.shared.vault.VaultPermissionLost
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Vault en mémoire : path -> (date de modification, contenu). */
private class FakeVault : VaultGateway {
    val files = mutableMapOf<String, Pair<Long, String>>()
    var failure: Exception? = null
    var reads = 0

    private fun check() { failure?.let { throw it } }

    override suspend fun fileNames(folder: String): Set<String> {
        check()
        val names = files.keys.filter { it.startsWith("$folder/") }.map { it.substringAfterLast('/') }.toSet()
        yield() // Laisse une autre capture s'intercaler : sans verrou, le test d'anti-collision échoue.
        return names
    }

    override suspend fun create(folder: String, name: String, content: String): VaultNote {
        check()
        val path = "$folder/$name"
        require(path !in files) { "écrasement de $path" }
        files[path] = 1L to content
        return VaultNote(path, path, 0)
    }

    override suspend fun listNotes(): List<VaultNote> {
        check()
        return files.map { (path, file) -> VaultNote(path, path, file.first) }
    }

    override suspend fun read(uri: String, maxChars: Int): String {
        reads++
        return files.getValue(uri).second.take(maxChars)
    }
}

@RunWith(RobolectricTestRunner::class)
class CaptureQuickNoteTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).allowMainThreadQueries().build()
    private val dao = db.vaultFtsDao()
    private val vault = FakeVault()
    private val index = IndexVaultNotes(vault, dao)
    private val capture = CaptureQuickNote(vault, index) { LocalDateTime.of(2026, 12, 17, 20, 5, 9) }

    @After fun close() = db.close()

    @Test fun `trois captures dans la meme seconde ont trois noms distincts`() = runTest {
        (1..3).map { async { capture.capture("note $it", CaptureSource.TEXT) } }.awaitAll()

        val base = "00 - Inbox/2026-12-17_200509 - Cairn"
        assertEquals(setOf("$base.md", "$base-2.md", "$base-3.md"), vault.files.keys)
    }

    @Test fun `le texte libre ne casse pas le frontmatter`() = runTest {
        val text = "clé: \"valeur\" # pas un commentaire\n---\ntags: [intrus]"

        capture.capture(text, CaptureSource.CLIPBOARD)

        assertEquals(
            "---\ncreated: 2026-12-17T20:05:09\nsource: clipboard\ntags: [cairn]\n---\n\n$text\n",
            vault.files.values.single().second,
        )
        val indexed = dao.search("intrus").single()
        assertEquals("[cairn]", indexed.tags)
        assertEquals(text, indexed.body)
    }

    @Test fun `vault absent, acces perdu et echec d'ecriture sont des resultats types`() = runTest {
        vault.failure = VaultNotConfigured()
        assertEquals(CaptureResult.VaultMissing, capture.capture("a", CaptureSource.TEXT))
        vault.failure = VaultPermissionLost()
        assertEquals(CaptureResult.VaultAccessLost, capture.capture("a", CaptureSource.TEXT))
        vault.failure = IOException("disque plein")
        assertTrue(capture.capture("a", CaptureSource.TEXT) is CaptureResult.WriteFailed)
        assertEquals(CaptureResult.EmptyText, capture.capture("  \n", CaptureSource.TEXT))
    }

    @Test fun `la synchronisation suit ajouts, modifications et suppressions`() = runTest {
        vault.files["a.md"] = 1L to "bonjour"
        vault.files["Perso/b.md"] = 1L to "---\ntags:\n  - velo\n---\nsortie"
        index.sync()
        assertEquals("Perso", dao.search("velo").single().folder)

        vault.reads = 0
        vault.files["a.md"] = 2L to "bonsoir"
        vault.files.remove("Perso/b.md")
        vault.files["c.md"] = 1L to "nouveau"
        index.sync()

        assertEquals(2, vault.reads)
        assertTrue(dao.search("bonjour").isEmpty())
        assertTrue(dao.search("sortie").isEmpty())
        assertEquals("a", dao.search("bonsoir").single().title)
        assertEquals("c", dao.search("nouveau").single().title)
    }

    @Test fun `un vault inaccessible ne vide pas l'index`() = runTest {
        vault.files["a.md"] = 1L to "bonjour"
        index.sync()
        vault.failure = VaultPermissionLost()

        runCatching { index.sync() }

        assertEquals(1, dao.search("bonjour").size)
    }

    @Test fun `presse-papiers vide, non textuel ou tres long`() = runTest {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        assertNull(clipboardText(context))

        clipboard.setPrimaryClip(ClipData.newRawUri("image", Uri.parse("content://media/1")))
        assertNull(clipboardText(context))

        val long = "mot ".repeat(15_000) + "fin"
        clipboard.setPrimaryClip(ClipData.newPlainText("texte", long))
        assertTrue(capture.capture(clipboardText(context)!!, CaptureSource.CLIPBOARD) is CaptureResult.Saved)
        assertTrue(vault.files.values.single().second.endsWith("fin\n"))
        assertEquals(1, dao.search("fin").size)
    }

    @Test fun `la route deterministe reconnait les commandes de capture`() = runTest {
        val router = DeterministicRouter(listOf(CaptureRoute(capture)))

        assertTrue(router.route("Note : acheter du pain") is CairnResult.Success)
        assertTrue(vault.files.values.single().second.endsWith("\nacheter du pain\n"))
        assertNull(router.route("notez bien ceci"))
        assertNull(router.route("note"))
    }

    @Test fun `seule une commande explicite est une demande de note`() {
        assertTrue(isNoteCommand(" note : acheter du pain "))
        assertTrue(!isNoteCommand("départ gravel demain à 8h"))
    }
}
