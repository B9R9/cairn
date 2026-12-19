package dev.cairn.agent.domains.departure

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeparturePlanDaoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).build()
    private val dao = db.departurePlanDao()

    @After fun close() = db.close()

    private fun plan(label: String, context: DepartureContext, time: Long, active: Boolean = true) =
        DeparturePlanEntity(
            label = label,
            contextType = context,
            departureTimeMillis = time,
            checklistCsv = DepartureChecklists.toCsv(DepartureChecklists.defaults(context)),
            active = active,
        )

    @Test fun `plan insere apparait dans active`() = runTest {
        val id = dao.insert(plan("Porvoo", DepartureContext.GENERAL, 1000L))

        val active = dao.observeActive().first()
        assertEquals(1, active.size)
        assertEquals("Porvoo", active.first().label)
    }

    @Test fun `setActive false retire de la file active`() = runTest {
        val id = dao.insert(plan("Porvoo", DepartureContext.GENERAL, 1000L))

        dao.setActive(id, false)

        assertTrue(dao.observeActive().first().isEmpty())
    }

    @Test fun `active trie par heure de depart`() = runTest {
        dao.insert(plan("A", DepartureContext.GENERAL, 3000L))
        dao.insert(plan("B", DepartureContext.GENERAL, 1000L))
        dao.insert(plan("C", DepartureContext.GENERAL, 2000L))

        val active = dao.active()
        assertEquals(listOf("B", "C", "A"), active.map { it.label })
    }

    @Test fun `updateChecklist modifie la checklist`() = runTest {
        val id = dao.insert(plan("Porvoo", DepartureContext.GENERAL, 1000L))

        dao.updateChecklist(id, "Clés,Téléphone")

        val updated = dao.byId(id)
        assertEquals("Clés,Téléphone", updated?.checklistCsv)
    }

    @Test fun `delete supprime le plan`() = runTest {
        val id = dao.insert(plan("Porvoo", DepartureContext.GENERAL, 1000L))

        dao.delete(id)

        assertTrue(dao.active().isEmpty())
    }
}
