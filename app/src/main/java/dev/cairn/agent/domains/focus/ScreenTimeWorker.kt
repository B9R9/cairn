package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.cairn.agent.shared.db.CairnDatabase
import java.time.LocalDate
import java.time.ZoneId

/**
 * Collecte le temps d'écran du jour, met à jour screen_usage_logs,
 * et émet un challenge factuel en cas de franchissement de seuil.
 */
class ScreenTimeWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!CollectScreenUsage.hasUsagePermission(context)) {
            return Result.success() // Permission non accordée, on réessaiera plus tard
        }

        val db = CairnDatabase.get(context)
        val dao = db.screenUsageLogDao()
        val today = LocalDate.now(ZoneId.systemDefault()).toString()

        val usages = CollectScreenUsage.collectToday(context)
        val thresholds = loadThresholds(context)

        for (usage in usages) {
            val threshold = thresholds[usage.packageName]
            val existing = dao.byDateAndPackage(today, usage.packageName)

            if (existing == null) {
                dao.upsert(
                    dev.cairn.agent.shared.db.ScreenUsageLogEntity(
                        date = today,
                        packageName = usage.packageName,
                        category = usage.category,
                        minutesUsed = usage.minutesUsed,
                        challengeTriggeredCount = 0,
                    )
                )
            } else {
                dao.updateUsage(today, usage.packageName, usage.minutesUsed, existing.challengeTriggeredCount)
            }

            // Challenge : franchissement de seuil non encore notifié ce jour
            if (threshold != null && usage.minutesUsed >= threshold) {
                val log = dao.byDateAndPackage(today, usage.packageName)
                if (log != null && log.challengeTriggeredCount == 0) {
                    postChallenge(usage.packageName, usage.minutesUsed, threshold)
                    dao.incrementChallenge(today, usage.packageName)
                }
            }
        }

        // Purger les logs de plus de 30 jours
        val cutoff = LocalDate.now(ZoneId.systemDefault()).minusDays(30).toString()
        dao.deleteOlderThan(cutoff)

        return Result.success()
    }

    private fun loadThresholds(context: Context): Map<String, Int> {
        // Seuils par défaut ; à configurer via FocusSettingsScreen (P4)
        val prefs = context.getSharedPreferences("cairn_focus_thresholds", Context.MODE_PRIVATE)
        return prefs.all.mapNotNull { (key, value) ->
            (value as? Int)?.let { key to it }
        }.toMap()
    }

    private fun postChallenge(packageName: String, minutes: Int, threshold: Int) {
        val appName = runCatching {
            val pm = applicationContext.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)

        val notification = NotificationCompat.Builder(applicationContext, DigestWorker.CHANNEL_DIGEST)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Temps d'écran")
            .setContentText("$appName : $minutes min aujourd'hui (seuil : $threshold min).")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(applicationContext)
            .notify(DigestWorker.DIGEST_NOTIFICATION_ID + 1, notification)
    }

    companion object {
        const val WORK_NAME = "cairn_screen_time_worker"
    }
}
