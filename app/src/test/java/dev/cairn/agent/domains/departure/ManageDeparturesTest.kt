package dev.cairn.agent.domains.departure

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ManageDeparturesTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).build()
    private val dao = db.departurePlanDao()
    private val departures = ManageDepartures(context, db)
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms

    @After fun close() = db.close()

    private fun plan(inMinutes: Long) = DeparturePlanEntity(
        label = "Départ gravel",
        contextType = DepartureContext.GRAVEL,
        departureTimeMillis = System.currentTimeMillis() + inMinutes * 60_000,
        checklistCsv = "Bidons,GPS",
    )

    @Test fun `creer un depart l'enregistre et programme ses trois alarmes`() = runTest {
        val saved = departures.create(plan(inMinutes = 90))

        assertEquals(listOf(saved), dao.active())
        assertEquals(
            listOf(60, 30, 10).map { saved.departureTimeMillis - it * 60_000L },
            alarms.map { it.triggerAtTime }.sorted(),
        )
    }

    @Test fun `annuler un depart supprime ses alarmes`() = runTest {
        val saved = departures.create(plan(inMinutes = 90))

        departures.cancel(saved)

        assertTrue(alarms.isEmpty())
        assertTrue(dao.active().isEmpty())
    }

    @Test fun `deplacer un depart remplace ses alarmes`() = runTest {
        val saved = departures.create(plan(inMinutes = 90))
        val moved = saved.copy(departureTimeMillis = System.currentTimeMillis() + 20 * 60_000)

        departures.update(moved)

        assertEquals(listOf(moved.departureTimeMillis - 10 * 60_000), alarms.map { it.triggerAtTime })
        assertEquals(moved, dao.byId(saved.id))
    }

    @Test fun `un element coche n'est plus enonce`() = runTest {
        val saved = departures.create(plan(inMinutes = 90))

        departures.setChecked(saved.id, "Bidons", true)

        val checked = dao.byId(saved.id)!!
        assertEquals(
            "Départ gravel, dans 10 minutes. À vérifier : GPS.",
            departureMessage(checked, DepartureAlarmScheduler.Stage.FINAL),
        )
        assertEquals(listOf("Bidons", "GPS"), DepartureChecklists.fromCsv(checked.checklistCsv))

        departures.setChecked(saved.id, "Bidons", false)
        assertEquals(saved.checklistCsv, dao.byId(saved.id)!!.checklistCsv)
    }

    @Test fun `apres un redemarrage les departs a venir sont reprogrammes et les autres desactives`() = runTest {
        val future = dao.insert(plan(inMinutes = 90))
        val past = dao.insert(plan(inMinutes = -5))
        assertTrue(alarms.isEmpty())

        departures.restoreAfterBoot()

        assertEquals(3, alarms.size)
        assertTrue(dao.byId(future)!!.active)
        assertFalse(dao.byId(past)!!.active)
    }
}
