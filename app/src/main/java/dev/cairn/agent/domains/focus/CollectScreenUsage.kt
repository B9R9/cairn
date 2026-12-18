package dev.cairn.agent.domains.focus

import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/** Collecte le temps d'écran via UsageStatsManager. */
object CollectScreenUsage {

    data class AppUsage(
        val packageName: String,
        val category: String,
        val minutesUsed: Int,
    )

    /**
     * Retourne le temps d'écran par application pour la journée locale courante.
     * Nécessite la permission PACKAGE_USAGE_STATS (réglages système).
     */
    fun collectToday(context: Context): List<AppUsage> {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = System.currentTimeMillis()

        val stats = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            startMillis,
            endMillis,
        ) ?: return emptyList()

        return stats
            .filter { it.totalTimeInForeground > 0 }
            .map { stat ->
                AppUsage(
                    packageName = stat.packageName,
                    category = "unspecified",
                    minutesUsed = (stat.totalTimeInForeground / 60_000L).toInt(),
                )
            }
            .sortedByDescending { it.minutesUsed }
    }

    /** Vérifie si la permission usage stats est accordée. */
    fun hasUsagePermission(context: Context): Boolean {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val start = end - 1000L
        return usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)?.isNotEmpty() == true
    }
}
