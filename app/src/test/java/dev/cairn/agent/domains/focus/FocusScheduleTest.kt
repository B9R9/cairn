package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.time.LocalTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FocusScheduleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setup() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun work(name: String): WorkInfo =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().single()

    @Test fun `l'ouverture de l'app planifie le digest et le temps d'ecran`() {
        FocusSchedule.ensure(context)
        FocusSchedule.ensure(context)

        assertEquals(WorkInfo.State.ENQUEUED, work(FocusSchedule.DAILY_DIGEST).state)
        // Sans délai initial, le premier relevé peut déjà être en cours.
        assertFalse(work(FocusSchedule.PERIODIC_SCREEN_TIME).state.isFinished)
    }

    @Test fun `changer l'heure deplace le prochain digest`() {
        FocusSchedule.ensure(context)
        val time = LocalTime.now().plusHours(3).withSecond(0).withNano(0)

        FocusSettings.setDigestTime(context, time)
        FocusSchedule.realignDigest(context)

        val expected = FocusSchedule.nextOccurrence(ZonedDateTime.now(), time).toInstant().toEpochMilli()
        assertEquals(expected, work(FocusSchedule.DAILY_DIGEST).nextScheduleTimeMillis)
    }

    @Test fun `le digest garde son heure locale au changement d'heure`() {
        // Passage à l'heure d'été en France dans la nuit du 27 au 28 mars 2027.
        val now = ZonedDateTime.parse("2027-03-27T18:00:05+01:00[Europe/Paris]")

        assertEquals(
            ZonedDateTime.parse("2027-03-28T18:00:00+02:00[Europe/Paris]"),
            FocusSchedule.nextOccurrence(now, LocalTime.of(18, 0)),
        )
    }

    @Test fun `un seuil vide ou nul est retire`() {
        ScreenTimeThresholds.set(context, "com.example.video", 30)
        assertEquals(mapOf("com.example.video" to 30), ScreenTimeThresholds.all(context))

        ScreenTimeThresholds.set(context, "com.example.video", 0)
        assertEquals(emptyMap<String, Int>(), ScreenTimeThresholds.all(context))
    }
}
