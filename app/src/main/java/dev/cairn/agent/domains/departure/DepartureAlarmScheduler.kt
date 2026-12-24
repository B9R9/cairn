package dev.cairn.agent.domains.departure

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Programme les jalons vocaux T-60, T-30, T-10 pour un plan de départ. */
class DepartureAlarmScheduler(private val context: Context) {

    enum class Stage(val offsetKey: String, val requestCodeSuffix: Int) {
        WAKE("wake_offset_min", 1),
        PREP("prep_offset_min", 2),
        FINAL("final_offset_min", 3),
    }

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    /** Programme tous les jalons futurs d'un plan. Ignore les jalons passés. */
    fun schedule(plan: DeparturePlanEntity) {
        if (!plan.active) return
        val now = System.currentTimeMillis()
        for (stage in Stage.entries) {
            val offsetMin = when (stage) {
                Stage.WAKE -> plan.wakeOffsetMin
                Stage.PREP -> plan.prepOffsetMin
                Stage.FINAL -> plan.finalOffsetMin
            }
            val triggerAt = plan.departureTimeMillis - offsetMin * 60_000L
            if (triggerAt <= now) continue // Jalon déjà passé, on le saute
            scheduleStage(plan.id, stage, triggerAt)
        }
    }

    /** Sans cette autorisation, les rappels peuvent arriver en retard. */
    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    /** Annule les 3 jalons d'un plan. */
    fun cancel(plan: DeparturePlanEntity) {
        for (stage in Stage.entries) {
            cancelStage(plan.id, stage)
        }
    }

    private fun scheduleStage(planId: Long, stage: Stage, triggerAt: Long) {
        val intent = Intent(context, VoiceReminderReceiver::class.java).apply {
            // Le reste est relu en base au déclenchement : la checklist a pu changer entre-temps.
            putExtra(EXTRA_PLAN_ID, planId)
            putExtra(EXTRA_STAGE, stage.name)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode(planId, stage),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canScheduleExact()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun cancelStage(planId: Long, stage: Stage) {
        val intent = Intent(context, VoiceReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode(planId, stage),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun requestCode(planId: Long, stage: Stage): Int =
        (planId * 10 + stage.requestCodeSuffix).toInt()

    companion object {
        const val EXTRA_PLAN_ID = "plan_id"
        const val EXTRA_STAGE = "stage"
    }
}
