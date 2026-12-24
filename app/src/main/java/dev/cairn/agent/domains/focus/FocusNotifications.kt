package dev.cairn.agent.domains.focus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Notifications du domaine Focus : digest et temps d'écran. */
object FocusNotifications {
    const val CHANNEL_ID = "cairn_digest"

    /** Android n'affiche rien si le canal n'existe pas, est coupé, ou si l'app n'a pas le droit de notifier. */
    fun canShow(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Digest et temps d'écran", NotificationManager.IMPORTANCE_LOW)
        )
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Retourne false si la notification n'a pas pu être affichée. */
    fun show(context: Context, id: Int, title: String, summary: String, details: String = summary): Boolean {
        if (!canShow(context)) return false
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (e: SecurityException) {
            Log.w("Cairn", "Notification refusée", e)
            false
        }
    }
}

/** Nom affiché d'une app, ou son package si elle n'est pas visible. */
fun appLabel(context: Context, packageName: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
}.getOrDefault(packageName)
