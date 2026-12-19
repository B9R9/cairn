package dev.cairn.agent.domains.departure

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class DepartureAlarmSchedulerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var scheduler: DepartureAlarmScheduler
    private lateinit var alarmManager: AlarmManager

    @Before fun setup() {
        alarmManager = context.getSystemService(AlarmManager::class.java)
        scheduler = DepartureAlarmScheduler(context)
    }

    private fun plan(id: Long, departureInMillis: Long) = DeparturePlanEntity(
        id = id,
        label = "Test",
        contextType = DepartureContext.GENERAL,
        departureTimeMillis = System.currentTimeMillis() + departureInMillis,
        checklistCsv = "Clés,Téléphone",
        active = true,
    )

    @Test fun `depart dans 90 min programme 3 alarmes`() {
        val p = plan(1L, 90 * 60_000L)

        scheduler.schedule(p)

        val shadows = shadowOf(alarmManager).scheduledAlarms
        assertEquals(3, shadows.size)
    }

    @Test fun `depart dans 20 min programme seulement T-10`() {
        val p = plan(2L, 20 * 60_000L)

        scheduler.schedule(p)

        val shadows = shadowOf(alarmManager).scheduledAlarms
        assertEquals(1, shadows.size)
    }

    @Test fun `depart passe ne programme aucune alarme`() {
        val p = plan(3L, -10 * 60_000L) // Départ il y a 10 min

        scheduler.schedule(p)

        val shadows = shadowOf(alarmManager).scheduledAlarms
        assertEquals(0, shadows.size)
    }

    @Test fun `cancel supprime les PendingIntents`() {
        val p = plan(4L, 90 * 60_000L)
        scheduler.schedule(p)
        assertEquals(3, shadowOf(alarmManager).scheduledAlarms.size)

        scheduler.cancel(p)

        // Vérifie que les PendingIntent sont annulés
        for (stage in DepartureAlarmScheduler.Stage.entries) {
            val intent = Intent(context, VoiceReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                (p.id * 10 + stage.requestCodeSuffix).toInt(),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            assertNull(pi)
        }
    }
}
