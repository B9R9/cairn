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
import dev.cairn.agent.domains.notifications.ManageNotifications
import dev.cairn.agent.domains.notifications.NotificationRules
import dev.cairn.agent.domains.notifications.Received
import java.time.LocalDateTime
import java.time.ZoneId

/** Un an : assez pour la prochaine échéance de n'importe quelle fiche annuelle. */
private const val HORIZON_DAYS = 366L

/** Le prochain moment où prévenir après [after], et les fiches concernées. */
internal fun nextAlarm(cards: List<Card>, after: LocalDateTime, rules: NotificationRules = NotificationRules()): Pair<LocalDateTime, List<Card>>? {
    val ringing = cards.filter { card -> moduleOf(card)?.app?.let(rules::rings) == true }
    fun on(day: java.time.LocalDate) = ringing.flatMap { card -> val module = moduleOf(card)!!; module.alarms(card, day).map { rules.moment(day.atTime(it), module.app) to card } }
    // Les heures calmes repoussent parfois un rappel de la veille au matin : deux jours se comparent toujours ensemble.
    var today = on(after.toLocalDate().minusDays(1))
    for (offset in 0..HORIZON_DAYS) {
        val tomorrow = on(after.toLocalDate().plusDays(offset))
        val due = (today + tomorrow).filter { it.first > after }
        val first = due.minOfOrNull { it.first }
        if (first != null) return first to due.filter { it.first == first }.map { it.second }.distinct()
        today = tomorrow
    }
    return null
}

/** Les [count] prochains rappels, un par fiche et par heure. */
internal fun upcoming(cards: List<Card>, now: LocalDateTime, rules: NotificationRules, count: Int): List<Pair<LocalDateTime, Card>> {
    val found = mutableListOf<Pair<LocalDateTime, Card>>()
    var after = now
    while (found.size < count) {
        val (at, due) = nextAlarm(cards, after, rules) ?: break
        found += due.map { at to it }
        after = at
    }
    return found.take(count)
}

/** Une seule alarme à la fois : la prochaine. Elle programme la suivante en sonnant. */
internal object ModuleAlarms {
    const val CHANNEL = "cairn_apps"
    private const val AT = "at"

    fun schedule(context: Context, cards: List<Card>, rules: NotificationRules, after: LocalDateTime = LocalDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val next = nextAlarm(cards, after, rules)
        val intent = Intent(context, ModuleAlarmReceiver::class.java).putExtra(AT, next?.first.toString())
        val pending = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (next == null) return alarms.cancel(pending)
        val at = next.first.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
    }

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun ring(context: Context, intent: Intent, cards: List<Card>, notices: ManageNotifications) {
        val rules = notices.rules.value
        val at = runCatching { LocalDateTime.parse(intent.getStringExtra(AT)) }.getOrNull() ?: return
        // Relues maintenant : une fiche cochée ou effacée entre-temps ne sonne pas.
        nextAlarm(cards, at.minusNanos(1), rules)?.takeIf { it.first == at }?.second?.forEach { card ->
            if (show(context, card, at)) notices.record(Received(at, moduleOf(card)!!.app, card.title, card.line(at.toLocalDate()), card.id))
        }
        // Une alarme en retard ne rejoue pas celles d'avant.
        schedule(context, cards, rules, maxOf(at, LocalDateTime.now()))
    }

    /** Faux si Android ne l'a pas affichée. */
    private fun show(context: Context, card: Card, at: LocalDateTime): Boolean {
        val app = moduleOf(card)?.app ?: return false
        if (!allowed(context)) return false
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
        return try {
            NotificationManagerCompat.from(context).notify("card", card.id.toInt(), shown.build())
            true
        } catch (e: SecurityException) {
            Log.w("Cairn", "Notification refusée", e)
            false
        }
    }
}

class ModuleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as CairnApp
        ModuleAlarms.ring(app, intent, app.modules.state.value.active, app.notices)
    }
}
