package dev.cairn.agent.shared.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PendingActionDaoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).build()
    private val dao = db.pendingActionDao()

    @After fun close() = db.close()

    private fun action(type: PendingActionType, createdAt: Long) =
        PendingActionEntity(type = type, payloadJson = """{"title":"Réunion"}""", createdAt = createdAt)

    @Test fun `une action inseree est lue en attente, la plus recente d'abord`() = runTest {
        val old = dao.insert(action(PendingActionType.MAIL_DRAFT, 1))
        val recent = dao.insert(action(PendingActionType.CALENDAR_EVENT, 2))

        val pending = dao.observeByStatus(PendingActionStatus.PENDING).first()

        assertEquals(listOf(recent, old), pending.map { it.id })
        assertEquals(PendingActionType.CALENDAR_EVENT, pending.first().type)
        assertEquals("""{"title":"Réunion"}""", pending.first().payloadJson)
    }

    @Test fun `une action confirmee quitte la file en attente`() = runTest {
        val id = dao.insert(action(PendingActionType.RECEIPT_ENTRY, 1))

        dao.updateStatus(id, PendingActionStatus.CONFIRMED)

        assertTrue(dao.observeByStatus(PendingActionStatus.PENDING).first().isEmpty())
        assertEquals(listOf(id), dao.observeByStatus(PendingActionStatus.CONFIRMED).first().map { it.id })
    }

    @Test fun `la suppression ne retire que l'action visee`() = runTest {
        val removed = dao.insert(action(PendingActionType.MAIL_DRAFT, 1))
        val kept = dao.insert(action(PendingActionType.MAIL_DRAFT, 2))

        dao.delete(removed)

        assertEquals(listOf(kept), dao.observeByStatus(PendingActionStatus.PENDING).first().map { it.id })
    }

    @Test fun `get renvoie toujours la meme instance`() {
        assertSame(CairnDatabase.get(context), CairnDatabase.get(context))
    }
}
