package dev.cairn.agent.domains.focus

import android.app.Notification
import android.service.notification.StatusBarNotification

/** Décide si une notification doit être mise en file pour le digest. */
object FilterNotification {

    /** Packages système à ignorer systématiquement. */
    private val SYSTEM_PACKAGES = setOf(
        "android",
        "com.android.systemui",
        "com.google.android.permissioncontroller",
    )

    /**
     * Retourne true si la notification doit être stockée pour le digest.
     * Filtre : anti-boucle (Cairn), système, ongoing, group_summary, appels urgents.
     */
    fun shouldQueue(sbn: StatusBarNotification, ownPackage: String): Boolean {
        val n = sbn.notification
        return shouldQueue(
            packageName = sbn.packageName,
            flags = n.flags,
            category = n.category,
            ownPackage = ownPackage,
        )
    }

    /** Version testable sans StatusBarNotification. */
    fun shouldQueue(
        packageName: String,
        flags: Int,
        category: String?,
        ownPackage: String,
    ): Boolean {
        // Anti-boucle : ne jamais stocker nos propres notifications
        if (packageName == ownPackage) return false
        // Packages système
        if (packageName in SYSTEM_PACKAGES) return false

        // Ignorer les notifications ongoing (musique, GPS, appel en cours)
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return false
        // Ignorer les résumés de groupe vides
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return false

        // Ignorer les appels entrants urgents
        if (Notification.CATEGORY_CALL == category) return false
        // Ignorer les alarmes
        if (Notification.CATEGORY_ALARM == category) return false
        // Ignorer les messages de navigation
        if (Notification.CATEGORY_NAVIGATION == category) return false

        return true
    }

    /** Clé de déduplication : package + title + body. */
    fun dedupeKey(sbn: StatusBarNotification): String {
        val n = sbn.notification
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        return dedupeKey(sbn.packageName, title, text)
    }

    /** Version testable sans StatusBarNotification. */
    fun dedupeKey(packageName: String, title: String, text: String): String =
        "$packageName|$title|$text"
}
