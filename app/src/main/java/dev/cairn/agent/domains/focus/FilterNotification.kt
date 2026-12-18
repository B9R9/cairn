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
        val pkg = sbn.packageName
        // Anti-boucle : ne jamais stocker nos propres notifications
        if (pkg == ownPackage) return false
        // Packages système
        if (pkg in SYSTEM_PACKAGES) return false

        val notification = sbn.notification
        val flags = notification.flags

        // Ignorer les notifications ongoing (musique, GPS, appel en cours)
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return false
        // Ignorer les résumés de groupe vides
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return false

        // Ignorer les appels entrants urgents (category CALL)
        if (Notification.CATEGORY_CALL == notification.category) return false
        // Ignorer les alarmes
        if (Notification.CATEGORY_ALARM == notification.category) return false
        // Ignorer les messages de navigation
        if (Notification.CATEGORY_NAVIGATION == notification.category) return false

        return true
    }

    /** Clé de déduplication : package + title + body. */
    fun dedupeKey(sbn: StatusBarNotification): String {
        val n = sbn.notification
        val title = n.extras.getString(Notification.EXTRA_TITLE) ?: ""
        val text = n.extras.getString(Notification.EXTRA_TEXT) ?: ""
        return "${sbn.packageName}|$title|$text"
    }
}
