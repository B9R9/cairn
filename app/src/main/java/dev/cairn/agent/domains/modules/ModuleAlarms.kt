package dev.cairn.agent.domains.modules

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dev.cairn.agent.app.CairnApp
import dev.cairn.agent.app.MainActivity
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Un an : assez pour la prochaine échéance de n'importe quelle fiche annuelle. */
private const val HORIZON_DAYS = 366L

/** Le prochain moment où prévenir après [after], et les fiches concernées. */
internal fun nextAlarm(cards: List<Card>, after: LocalDateTime): Pair<LocalDateTime, List<Card>>? {
    for (offset in 0..HORIZON_DAYS) {
        val day = after.toLocalDate().plusDays(offset)
        val due = cards.flatMap { card -> moduleOf(card)?.alarms(card, day).orEmpty().map { day.atTime(it) to card } }.filter { it.first > after }
        val first = due.minOfOrNull { it.first } ?: continue
        return first to due.filter { it.first == first }.map { it.second }.distinct()
    }
    return null
}

/** Une seule alarme à la fois : la prochaine. Elle programme la suivante en sonnant. */
internal object ModuleAlarms {
    const val CHANNEL = "cairn_apps"
    private const val AT = "at"

    fun schedule(context: Context, cards: List<Card>, after: LocalDateTime = LocalDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val next = nextAlarm(cards, after)
        val intent = Intent(context, ModuleAlarmReceiver::class.java).putExtra(AT, next?.first.toString())
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (next == null) return alarms.cancel(pending)
        val at = next.first.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun ring(context: Context, intent: Intent, cards: List<Card>) {
        val at = runCatching { LocalDateTime.parse(intent.getStringExtra(AT)) }.getOrNull() ?: return
        // Relues maintenant : une fiche cochée ou effacée entre-temps ne sonne pas.
        nextAlarm(cards, at.minusNanos(1))?.takeIf { it.first == at }?.second?.forEach { show(context, it, at) }
        // Une alarme en retard ne rejoue pas celles d'avant.
        schedule(context, cards, maxOf(at, LocalDateTime.now()))
    }

    private fun show(context: Context, card: Card, at: LocalDateTime) {
        val app = moduleOf(card)?.app ?: return
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Rappels de tes apps", NotificationManager.IMPORTANCE_DEFAULT))
        fun notification(title: String, text: String) = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title).setContentText(text)
        val open = PendingIntent.getActivity(
            context, card.id.toInt(), Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val shown = notification(card.title, card.line(at.toLocalDate())).setContentIntent(open).setAutoCancel(true)
            // Un médicament ou un rendez-vous n'a pas à se lire sur l'écran verrouillé.
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(notification("Cairn", "Un rappel de ${app.label}").build())
        try {
            NotificationManagerCompat.from(context).notify("card", card.id.toInt(), shown.build())
        } catch (e: SecurityException) {
            Log.w("Cairn", "Notification refusée", e)
        }
    }
}

class ModuleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as CairnApp
        ModuleAlarms.ring(app, intent, app.modules.state.value.active)
    }
}
