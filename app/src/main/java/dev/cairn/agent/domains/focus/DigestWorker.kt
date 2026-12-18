package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.cairn.agent.R
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity

/** Publie un résumé groupé des notifications en attente, puis les marque digérées. */
class DigestWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = CairnDatabase.get(applicationContext)
        val dao = db.queuedNotificationDao()

        val pending = dao.pending()
        if (pending.isEmpty()) return Result.success()

        postDigestNotification(pending)
        dao.markDigested(pending.map { it.id })

        // Nettoyer les anciennes notifications digérées (> 7 jours)
        val weekAgo = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L
        dao.deleteOlderThan(weekAgo)

        return Result.success()
    }

    private fun postDigestNotification(pending: List<QueuedNotificationEntity>) {
        val count = pending.size
        val apps = pending.map { it.packageName }.distinct().size

        val title = if (count == 1) "1 notification" else "$count notifications"
        val content = buildString {
            append("${pending.take(3).joinToString(" · ") { truncate(it.title, 40) }}")
            if (count > 3) append(" … et ${count - 3} autre(s)")
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_DIGEST)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify(DIGEST_NOTIFICATION_ID, notification)
    }

    private fun truncate(s: String, max: Int): String =
        if (s.length <= max) s else s.take(max - 1) + "…"

    companion object {
        const val CHANNEL_DIGEST = "cairn_digest"
        const val DIGEST_NOTIFICATION_ID = 9001
        const val WORK_NAME = "cairn_digest_worker"
    }
}
