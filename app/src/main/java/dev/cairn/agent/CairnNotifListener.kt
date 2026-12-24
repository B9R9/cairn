package dev.cairn.agent

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.cairn.agent.domains.focus.FilterNotification
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Écoute les notifications : diagnostic + file d'attente pour le digest. */
class CairnNotifListener : NotificationListenerService() {

    private val db by lazy { CairnDatabase.get(this) }
    private val ioScope = CoroutineScope(Dispatchers.IO)

    override fun onListenerConnected() {
        DiagStore.putLong(this, KEY_CONNECTED_AT, System.currentTimeMillis())
        DiagStore.log(this, "Écoute des notifications connectée")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // Diagnostic (comportement historique conservé)
        if (sbn.packageName != packageName) {
            DiagStore.increment(this, KEY_COUNT)
            DiagStore.putString(this, KEY_LAST_PACKAGE, sbn.packageName)
            DiagStore.putLong(this, KEY_LAST_AT, System.currentTimeMillis())
        }

        // File digest : filtrer puis stocker
        if (!FilterNotification.shouldQueue(sbn, packageName)) return

        val n = sbn.notification
        val title = n.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)?.toString().orEmpty()

        // Déduplication fenêtre courte (même seconde)
        val now = System.currentTimeMillis()
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (now - prefs.getLong(KEY_LAST_QUEUED_AT, 0L) < 1000 &&
            prefs.getString(KEY_LAST_DEDUPE, "") == FilterNotification.dedupeKey(sbn)
        ) return

        prefs.edit()
            .putLong(KEY_LAST_QUEUED_AT, now)
            .putString(KEY_LAST_DEDUPE, FilterNotification.dedupeKey(sbn))
            .apply()

        val entity = QueuedNotificationEntity(
            packageName = sbn.packageName,
            title = title,
            body = text,
            receivedAt = now,
            digested = false,
        )

        // Insertion asynchrone pour ne pas bloquer le callback binder
        ioScope.launch {
            runCatching { db.queuedNotificationDao().insert(entity) }
        }
    }

    companion object {
        const val KEY_COUNT = "notif_count"
        const val KEY_LAST_PACKAGE = "notif_last_pkg"
        const val KEY_LAST_AT = "notif_last_at"
        const val KEY_CONNECTED_AT = "notif_connected_at"

        private const val PREFS_NAME = "cairn_notif_queue"
        private const val KEY_LAST_QUEUED_AT = "last_queued_at"
        private const val KEY_LAST_DEDUPE = "last_dedupe"
    }
}
