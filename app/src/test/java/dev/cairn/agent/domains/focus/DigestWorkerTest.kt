package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DigestWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
    }

    @Test fun `worker sur base vide reussit`() = runTest {
        val worker = TestListenableWorkerBuilder<DigestWorker>(context).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)
    }

    @Test fun `worker marque les notifications en attente comme digerees`() = runTest {
        val dao = CairnDatabase.get(context).queuedNotificationDao()
        // Nettoyer avant
        dao.pending().forEach { dao.markDigested(listOf(it.id)) }

        dao.insert(
            QueuedNotificationEntity(
                packageName = "com.example.app",
                title = "Test",
                body = "Body",
                receivedAt = 1000L,
            )
        )
        assertEquals(1, dao.pendingCount())

        val worker = TestListenableWorkerBuilder<DigestWorker>(context).build()
        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(0, dao.pendingCount())
    }
}
