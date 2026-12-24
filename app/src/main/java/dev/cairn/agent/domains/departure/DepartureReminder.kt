package dev.cairn.agent.domains.departure

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Phrase énoncée à un jalon : seuls les éléments non cochés sont cités. */
fun departureMessage(plan: DeparturePlanEntity, stage: DepartureAlarmScheduler.Stage): String {
    val minutes = when (stage) {
        DepartureAlarmScheduler.Stage.WAKE -> plan.wakeOffsetMin
        DepartureAlarmScheduler.Stage.PREP -> plan.prepOffsetMin
        DepartureAlarmScheduler.Stage.FINAL -> plan.finalOffsetMin
    }
    val remaining = DepartureChecklists.remaining(plan.checklistCsv)
    val checklist = if (remaining.isEmpty()) "Tout est prêt." else "À vérifier : ${remaining.joinToString(", ")}."
    return "${plan.label}, dans $minutes minutes. $checklist"
}

/** Notification de secours quand l'annonce vocale est impossible. */
object DepartureAlert {
    private const val CHANNEL_ID = "cairn_departure_alert"
    private const val NOTIFICATION_BASE = 9200

    fun show(context: Context, plan: DeparturePlanEntity, stage: DepartureAlarmScheduler.Stage) {
        val text = departureMessage(plan, stage)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Départs sans annonce vocale", NotificationManager.IMPORTANCE_HIGH)
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(plan.label)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_BASE + plan.id.toInt(), notification)
        } catch (e: SecurityException) {
            Log.w("Cairn", "Notification de départ refusée", e)
        }
    }
}
