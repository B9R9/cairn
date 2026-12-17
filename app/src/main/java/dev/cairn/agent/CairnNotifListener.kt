package dev.cairn.agent

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/** Test de la brique « digest des notifications » : compte ce qui arrive, sans rien stocker d'autre. */
class CairnNotifListener : NotificationListenerService() {

    override fun onListenerConnected() {
        DiagStore.putLong(this, KEY_CONNECTED_AT, System.currentTimeMillis())
        DiagStore.log(this, "Écoute des notifications connectée")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        DiagStore.increment(this, KEY_COUNT)
        DiagStore.putString(this, KEY_LAST_PACKAGE, sbn.packageName)
        DiagStore.putLong(this, KEY_LAST_AT, System.currentTimeMillis())
    }

    companion object {
        const val KEY_COUNT = "notif_count"
        const val KEY_LAST_PACKAGE = "notif_last_pkg"
        const val KEY_LAST_AT = "notif_last_at"
        const val KEY_CONNECTED_AT = "notif_connected_at"
    }
}
