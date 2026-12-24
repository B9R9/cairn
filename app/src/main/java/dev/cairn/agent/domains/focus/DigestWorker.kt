package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.QueuedNotificationEntity

/** Publie un résumé groupé des notifications en attente, puis les marque digérées. */
class DigestWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = CairnDatabase.get(applicationContext).queuedNotificationDao()

        val pending = dao.pending()
        if (pending.isNotEmpty() && publish(pending)) {
            // Par lots : SQLite limite le nombre de paramètres d'une requête.
            pending.map { it.id }.chunked(500).forEach { dao.markDigested(it) }
        }

        // Lues ou non, les notifications de plus de 7 jours sont effacées.
        dao.deleteOlderThan(System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000L)

        if (FocusSchedule.DAILY_DIGEST in tags) FocusSchedule.realignDigest(applicationContext)
        return Result.success()
    }

    /** Retourne false si rien n'a été affiché : les notifications restent alors en attente. */
    private fun publish(pending: List<QueuedNotificationEntity>): Boolean {
        val lines = digestLines(pending) { appLabel(applicationContext, it) }
        return FocusNotifications.show(
            applicationContext,
            DIGEST_NOTIFICATION_ID,
            title = if (pending.size == 1) "1 notification" else "${pending.size} notifications",
            summary = lines.first(),
            details = lines.joinToString("\n"),
        )
    }

    companion object {
        const val DIGEST_NOTIFICATION_ID = 9001
        const val WORK_NAME = "cairn_digest_worker"
    }
}

/** Une ligne par app, la plus bavarde d'abord : « Messages (3) : Alice, Bob ». */
internal fun digestLines(pending: List<QueuedNotificationEntity>, label: (String) -> String): List<String> =
    pending.groupBy { it.packageName }.entries.sortedByDescending { it.value.size }.map { (app, items) ->
        val titles = items.map { it.title }.filter { it.isNotBlank() }.distinct()
        val shown = titles.take(3).joinToString(", ") { if (it.length <= 40) it else it.take(39) + "…" }
        "${label(app)} (${items.size})" + if (shown.isEmpty()) "" else " : $shown"
    }
