package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity
import dev.cairn.agent.shared.db.ScreenUsageLogEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FocusDaoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, CairnDatabase::class.java).build()
    private val notifDao = db.queuedNotificationDao()
    private val usageDao = db.screenUsageLogDao()

    @After fun close() = db.close()

    private fun notif(pkg: String, title: String = "T", body: String = "B", at: Long = 1000L) =
        QueuedNotificationEntity(
            packageName = pkg,
            title = title,
            body = body,
            receivedAt = at,
        )

    // --- QueuedNotificationDao ---

    @Test fun `notification inseree apparait en pending`() = runTest {
        notifDao.insert(notif("com.google.android.gm", title = "Email", body = "Bonjour"))

        val pending = notifDao.observePending().first()
        assertEquals(1, pending.size)
        assertEquals("com.google.android.gm", pending.first().packageName)
    }

    @Test fun `markDigested retire de la file pending`() = runTest {
        val id = notifDao.insert(notif("com.whatsapp", title = "Message", body = "Hello"))

        notifDao.markDigested(listOf(id))

        assertTrue(notifDao.observePending().first().isEmpty())
        assertEquals(0, notifDao.pendingCount())
    }

    @Test fun `pendingCount compte correctement`() = runTest {
        notifDao.insert(notif("app.a", at = 1L))
        notifDao.insert(notif("app.b", at = 2L))

        assertEquals(2, notifDao.pendingCount())
    }

    // --- ScreenUsageLogDao ---

    @Test fun `upsert cree un log journalier`() = runTest {
        usageDao.upsert(
            ScreenUsageLogEntity(
                date = "2026-12-18",
                packageName = "com.spotify.music",
                category = "media",
                minutesUsed = 45,
            )
        )

        val logs = usageDao.byDate("2026-12-18")
        assertEquals(1, logs.size)
        assertEquals(45, logs.first().minutesUsed)
    }

    @Test fun `updateUsage met a jour les minutes`() = runTest {
        usageDao.upsert(
            ScreenUsageLogEntity("2026-12-18", "com.spotify.music", "media", 30)
        )

        usageDao.updateUsage("2026-12-18", "com.spotify.music", 60, 0)

        val log = usageDao.byDateAndPackage("2026-12-18", "com.spotify.music")
        assertEquals(60, log?.minutesUsed)
    }

    @Test fun `incrementChallenge incremente le compteur`() = runTest {
        usageDao.upsert(
            ScreenUsageLogEntity("2026-12-18", "com.spotify.music", "media", 45)
        )

        usageDao.incrementChallenge("2026-12-18", "com.spotify.music")
        usageDao.incrementChallenge("2026-12-18", "com.spotify.music")

        val log = usageDao.byDateAndPackage("2026-12-18", "com.spotify.music")
        assertEquals(2, log?.challengeTriggeredCount)
    }

    @Test fun `logs trie par minutes decroissantes`() = runTest {
        usageDao.upsert(ScreenUsageLogEntity("2026-12-18", "app.a", "misc", 10))
        usageDao.upsert(ScreenUsageLogEntity("2026-12-18", "app.b", "misc", 90))
        usageDao.upsert(ScreenUsageLogEntity("2026-12-18", "app.c", "misc", 45))

        val logs = usageDao.byDate("2026-12-18")
        assertEquals(listOf("app.b", "app.c", "app.a"), logs.map { it.packageName })
    }

    @Test fun `purge des logs anciens`() = runTest {
        usageDao.upsert(ScreenUsageLogEntity("2026-11-01", "app.a", "misc", 10))
        usageDao.upsert(ScreenUsageLogEntity("2026-12-18", "app.b", "misc", 20))

        usageDao.deleteOlderThan("2026-12-01")

        assertTrue(usageDao.byDate("2026-11-01").isEmpty())
        assertEquals(1, usageDao.byDate("2026-12-18").size)
    }
}
