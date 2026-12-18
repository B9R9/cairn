package dev.cairn.agent.shared.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VaultFtsDaoTest {
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), CairnDatabase::class.java
    ).build()
    private val dao = db.vaultFtsDao()

    @After fun close() = db.close()

    private fun note(uri: String, title: String, body: String, updatedAt: Long = 1) = VaultFtsEntity(
        docUri = uri, title = title, folder = "00 - Inbox", body = body, tags = "cairn", updatedAt = updatedAt
    )

    private suspend fun uris(text: String) = dao.search(text).map { it.docUri }

    @Test fun `aucun resultat sur une base vide`() = runTest {
        assertTrue(dao.search("vélo").isEmpty())
    }

    @Test fun `les accents et la casse sont ignores dans les deux sens`() = runTest {
        dao.upsert(note("a", "Forêt", "Sortie à vélo, départ décalé"))
        dao.upsert(note("b", "Courses", "Creme fraiche"))

        assertEquals(listOf("a"), uris("velo"))
        assertEquals(listOf("a"), uris("FORÊT"))
        assertEquals(listOf("b"), uris("crème fraîche"))
    }

    @Test fun `un prefixe suffit et tous les mots sont requis`() = runTest {
        dao.upsert(note("a", "Gravel", "Boucle autour du lac"))

        assertEquals(listOf("a"), uris("grav bouc"))
        assertTrue(uris("gravel montagne").isEmpty())
    }

    @Test fun `la syntaxe MATCH saisie par l'utilisateur est neutralisee`() = runTest {
        dao.upsert(note("a", "Eau", "Boire de l'eau ou une orange"))

        assertEquals(listOf("a"), uris("l'eau"))
        assertEquals(listOf("a"), uris("\"eau (boire:*"))
        assertEquals(listOf("a"), uris("eau OR"))
        assertTrue(uris(" \"*- ").isEmpty())
    }

    @Test fun `upsert remplace la note de meme URI`() = runTest {
        dao.upsert(note("a", "Brouillon", "ancien texte"))
        dao.upsert(note("a", "Brouillon", "nouveau contenu"))

        assertTrue(uris("ancien").isEmpty())
        assertEquals(listOf("a"), uris("brouillon"))
    }

    @Test fun `les notes les plus recentes sortent en premier`() = runTest {
        dao.upsert(note("recent", "Note", "", updatedAt = 1_000))
        dao.upsert(note("ancien", "Note", "", updatedAt = 999))

        assertEquals(listOf("recent", "ancien"), uris("note"))
    }

    @Test fun `deleteByUri retire la note de l'index`() = runTest {
        dao.upsert(note("a", "Note", ""))

        dao.deleteByUri("a")

        assertTrue(uris("note").isEmpty())
    }

    @Test fun `cairnNotes retourne uniquement les notes taguees cairn, les plus recentes d abord`() = runTest {
        dao.upsert(note("cairn-1", "Note Cairn", "", updatedAt = 1_000))
        dao.upsert(VaultFtsEntity(
            docUri = "perso", title = "Perso", folder = "Perso", body = "", tags = "velo", updatedAt = 2_000,
        ))
        dao.upsert(note("cairn-2", "Note Cairn", "", updatedAt = 500))

        assertEquals(listOf("cairn-1", "cairn-2"), dao.cairnNotes().map { it.docUri })
    }
}
