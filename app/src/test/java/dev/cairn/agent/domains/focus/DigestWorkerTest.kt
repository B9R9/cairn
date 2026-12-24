package dev.cairn.agent.domains.focus

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class DigestWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val notifications = context.getSystemService(NotificationManager::class.java)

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
        // Sans canal existant, Android n'affiche rien : le résumé doit être réellement publié.
        val shown = shadowOf(notifications).getNotification(DigestWorker.DIGEST_NOTIFICATION_ID)
        assertNotNull(shown)
        assertNotNull(notifications.getNotificationChannel(shown.channelId))
    }

    @Test fun `notifications interdites, rien n'est marque comme lu`() = runTest {
        shadowOf(notifications).setNotificationsEnabled(false)
        val dao = CairnDatabase.get(context).queuedNotificationDao()
        dao.pending().forEach { dao.markDigested(listOf(it.id)) }
        dao.insert(
            QueuedNotificationEntity(
                packageName = "com.example.app", title = "Test", body = "", receivedAt = System.currentTimeMillis(),
            )
        )

        TestListenableWorkerBuilder<DigestWorker>(context).build().doWork()

        assertEquals(1, dao.pendingCount())
    }

    @Test fun `le resume regroupe par app, la plus bavarde d'abord`() {
        fun notif(app: String, title: String) =
            QueuedNotificationEntity(packageName = app, title = title, body = "", receivedAt = 1)

        assertEquals(
            listOf("CHAT (3) : Alice, Bob", "MAIL (1) : Facture"),
            digestLines(
                listOf(notif("mail", "Facture"), notif("chat", "Alice"), notif("chat", "Bob"), notif("chat", "Alice"))
            ) { it.uppercase() },
        )
    }
}
