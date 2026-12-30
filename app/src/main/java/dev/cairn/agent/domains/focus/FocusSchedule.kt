package dev.cairn.agent.domains.focus

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dev.cairn.agent.shared.db.CairnDatabase
import java.util.concurrent.TimeUnit

/** Planifie le relevé du temps d'écran. WorkManager survit au redémarrage. */
object FocusSchedule {
    const val PERIODIC_SCREEN_TIME = "cairn_screen_time_periodic"

    /** À l'ouverture de l'app : ne touche pas à ce qui est déjà planifié. */
    fun ensure(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_SCREEN_TIME,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ScreenTimeWorker>(30, TimeUnit.MINUTES).build(),
        )
    }

    fun refreshScreenTime(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            ScreenTimeWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<ScreenTimeWorker>().build(),
        )
    }
}

/** Cairn ne lit plus les notifications : efface ce qu'une version précédente a planifié et gardé. */
internal object RetiredDigest {
    val WORKS = listOf("cairn_digest_daily", "cairn_digest_worker")

    suspend fun erase(context: Context, database: CairnDatabase) {
        WORKS.forEach { WorkManager.getInstance(context).cancelUniqueWork(it) }
        database.queuedNotificationDao().clear()
        listOf("cairn_notif_queue", "cairn_focus_settings").forEach(context::deleteSharedPreferences)
    }
}
