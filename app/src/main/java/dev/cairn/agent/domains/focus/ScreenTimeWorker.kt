package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.cairn.agent.Checks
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
        if (!Checks.usageAllowed(context)) {
            return Result.success() // Permission non accordée, on réessaiera plus tard
        }

        val db = CairnDatabase.get(context)
        val dao = db.screenUsageLogDao()
        val today = LocalDate.now(ZoneId.systemDefault()).toString()

        val usages = CollectScreenUsage.collectToday(context)
        val thresholds = ScreenTimeThresholds.all(context)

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
                    val name = appLabel(context, usage.packageName)
                    val shown = FocusNotifications.show(
                        context,
                        NOTIFICATION_BASE + usage.packageName.hashCode().mod(1000),
                        title = "Temps d'écran",
                        summary = "$name : ${usage.minutesUsed} min aujourd'hui (seuil : $threshold min).",
                    )
                    if (shown) dao.incrementChallenge(today, usage.packageName)
                }
            }
        }

        // Purger les logs de plus de 30 jours
        val cutoff = LocalDate.now(ZoneId.systemDefault()).minusDays(30).toString()
        dao.deleteOlderThan(cutoff)

        return Result.success()
    }

    companion object {
        /** Un identifiant par app : deux seuils franchis ne se remplacent pas. */
        private const val NOTIFICATION_BASE = 10_000
        const val WORK_NAME = "cairn_screen_time_worker"
    }
}

/** Seuils quotidiens en minutes, par package. */
object ScreenTimeThresholds {
    private const val PREFS = "cairn_focus_thresholds"

    fun all(context: Context): Map<String, Int> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all
            .mapNotNull { (key, value) -> (value as? Int)?.let { key to it } }.toMap()

    /** [minutes] null ou nul retire le seuil. */
    fun set(context: Context, packageName: String, minutes: Int?) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (minutes == null || minutes <= 0) edit.remove(packageName) else edit.putInt(packageName, minutes)
        edit.apply()
    }
}
