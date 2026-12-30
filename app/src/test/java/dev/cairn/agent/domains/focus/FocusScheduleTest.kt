package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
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

    @Test fun `l'ouverture de l'app planifie le temps d'ecran`() {
        FocusSchedule.ensure(context)
        FocusSchedule.ensure(context)

        // Sans délai initial, le premier relevé peut déjà être en cours.
        assertFalse(work(FocusSchedule.PERIODIC_SCREEN_TIME).state.isFinished)
    }

    @Test fun `ce que l'ancien resume des notifications a garde est efface`() = runTest {
        val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).build()
        db.queuedNotificationDao().insert(QueuedNotificationEntity(packageName = "chat", title = "Alice", body = "Privé", receivedAt = 1))
        RetiredDigest.WORKS.forEach {
            WorkManager.getInstance(context).enqueueUniqueWork(
                it, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ScreenTimeWorker>().setInitialDelay(1, TimeUnit.DAYS).build(),
            )
        }

        RetiredDigest.erase(context, db)

        assertEquals(0, db.queuedNotificationDao().count())
        RetiredDigest.WORKS.forEach { assertEquals(WorkInfo.State.CANCELLED, work(it).state) }
        db.close()
    }

    @Test fun `un seuil vide ou nul est retire`() {
        ScreenTimeThresholds.set(context, "com.example.video", 30)
        assertEquals(mapOf("com.example.video" to 30), ScreenTimeThresholds.all(context))

        ScreenTimeThresholds.set(context, "com.example.video", 0)
        assertEquals(emptyMap<String, Int>(), ScreenTimeThresholds.all(context))
    }
}
