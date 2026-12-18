package dev.cairn.agent.domains.focus

import android.app.Notification
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterNotificationTest {

    private val ownPackage = "dev.cairn.agent"

    @Test fun `anti-boucle notification Cairn jamais en file`() {
        assertFalse(
            FilterNotification.shouldQueue(
                packageName = ownPackage,
                flags = 0,
                category = null,
                ownPackage = ownPackage,
            )
        )
    }

    @Test fun `packages systeme ignores`() {
        assertFalse(
            FilterNotification.shouldQueue("android", 0, null, ownPackage)
        )
        assertFalse(
            FilterNotification.shouldQueue("com.android.systemui", 0, null, ownPackage)
        )
    }

    @Test fun `ongoing event ignore`() {
        assertFalse(
            FilterNotification.shouldQueue(
                "com.spotify.music",
                Notification.FLAG_ONGOING_EVENT,
                null,
                ownPackage,
            )
        )
    }

    @Test fun `group summary ignore`() {
        assertFalse(
            FilterNotification.shouldQueue(
                "com.whatsapp",
                Notification.FLAG_GROUP_SUMMARY,
                null,
                ownPackage,
            )
        )
    }

    @Test fun `category call ignore`() {
        assertFalse(
            FilterNotification.shouldQueue(
                "com.android.dialer",
                0,
                Notification.CATEGORY_CALL,
                ownPackage,
            )
        )
    }

    @Test fun `category alarm ignore`() {
        assertFalse(
            FilterNotification.shouldQueue(
                "com.android.alarmclock",
                0,
                Notification.CATEGORY_ALARM,
                ownPackage,
            )
        )
    }

    @Test fun `notification normale passee en file`() {
        assertTrue(
            FilterNotification.shouldQueue(
                "com.google.android.gm",
                0,
                null,
                ownPackage,
            )
        )
    }

    @Test fun `dedupe key stable`() {
        val k1 = FilterNotification.dedupeKey("com.gm", "Sujet", "Corps")
        val k2 = FilterNotification.dedupeKey("com.gm", "Sujet", "Corps")
        assertTrue(k1 == k2)
    }
}
