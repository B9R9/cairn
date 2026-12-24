package dev.cairn.agent.domains.agenda

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.PendingActionEntity
import dev.cairn.agent.shared.db.PendingActionStatus
import dev.cairn.agent.shared.db.PendingActionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConfirmCalendarEventTest {
    private val db = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(), CairnDatabase::class.java
    ).build()
    private val dao = db.pendingActionDao()
    private val draft = CalendarEventDraft("RDV", "2027-01-15T14:30:00+01:00", 60)

    @After fun close() = db.close()

    private suspend fun pendingAction() = dao.insert(
        PendingActionEntity(type = PendingActionType.CALENDAR_EVENT, payloadJson = "{}", createdAt = 1)
    )

    @Test fun `sans agenda modifiable l'action reste a valider`() = runTest {
        val id = pendingAction()

        assertNotNull(ConfirmCalendarEvent(dao) { false }.confirm(id, draft))
        assertEquals(PendingActionStatus.PENDING, dao.statusOf(id))
    }

    @Test fun `une erreur d'ecriture laisse l'action a valider`() = runTest {
        val id = pendingAction()

        assertNotNull(ConfirmCalendarEvent(dao) { throw SecurityException("refusé") }.confirm(id, draft))
        assertEquals(PendingActionStatus.PENDING, dao.statusOf(id))
    }

    @Test fun `un double tap ne cree qu'un evenement`() = runTest {
        val id = pendingAction()
        var created = 0
        val confirm = ConfirmCalendarEvent(dao) { created++; true }

        assertNull(confirm.confirm(id, draft))
        assertNull(confirm.confirm(id, draft))

        assertEquals(1, created)
        assertEquals(PendingActionStatus.CONFIRMED, dao.statusOf(id))
    }
}
