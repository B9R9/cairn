package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

/** Heure du digest, choisie dans Réglages. */
object FocusSettings {
    private const val PREFS = "cairn_focus_settings"

    fun digestTime(context: Context): LocalTime {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return LocalTime.of(prefs.getInt("digest_hour", 18), prefs.getInt("digest_minute", 0))
    }

    fun setDigestTime(context: Context, time: LocalTime) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("digest_hour", time.hour)
            .putInt("digest_minute", time.minute)
            .apply()
    }
}

/** Planifie le digest quotidien et le relevé du temps d'écran. WorkManager survit au redémarrage. */
object FocusSchedule {
    const val DAILY_DIGEST = "cairn_digest_daily"
    const val PERIODIC_SCREEN_TIME = "cairn_screen_time_periodic"

    /** À l'ouverture de l'app : ne touche pas à ce qui est déjà planifié. */
    fun ensure(context: Context) {
        enqueueDigest(context, ExistingPeriodicWorkPolicy.KEEP)
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_SCREEN_TIME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ScreenTimeWorker>(30, TimeUnit.MINUTES).build(),
        )
    }

    /**
     * Recale le prochain digest sur l'heure réglée : après un changement de réglage, et après chaque
     * passage pour ne pas dériver (changement d'heure, exécution retardée par Android).
     */
    fun realignDigest(context: Context) = enqueueDigest(context, ExistingPeriodicWorkPolicy.UPDATE)

    fun digestNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            DigestWorker.WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DigestWorker>().build(),
        )
    }

    fun refreshScreenTime(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            ScreenTimeWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<ScreenTimeWorker>().build(),
        )
    }

    private fun enqueueDigest(context: Context, policy: ExistingPeriodicWorkPolicy) {
        val next = nextOccurrence(ZonedDateTime.now(), FocusSettings.digestTime(context))
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            DAILY_DIGEST,
            policy,
            PeriodicWorkRequestBuilder<DigestWorker>(1, TimeUnit.DAYS)
                .addTag(DAILY_DIGEST)
                .setNextScheduleTimeOverride(next.toInstant().toEpochMilli())
                .build(),
        )
    }

    internal fun nextOccurrence(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }
}
