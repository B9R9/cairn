package dev.cairn.agent

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Locale

/**
 * Test de la brique « séquence de départ » : alarme exacte qui se déclenche même en veille,
 * puis notification + annonce vocale avec atténuation (ducking) de la musique en cours.
 */
class AlarmTestReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val scheduled = intent.getLongExtra(EXTRA_SCHEDULED_AT, 0L)
        val now = System.currentTimeMillis()
        val delaySec = if (scheduled > 0) (now - scheduled) / 1000.0 else Double.NaN
        DiagStore.putLong(app, KEY_FIRED_AT, now)
        DiagStore.putString(app, KEY_DELAY, String.format(Locale.US, "%.1f", delaySec))
        DiagStore.log(app, "Alarme prévue ${DiagStore.formatTime(scheduled)} déclenchée, retard ${"%.1f".format(Locale.US, delaySec)} s")

        postNotification(app, delaySec)

        val pending = goAsync()
        speak(app, "Cairn. Test de départ. L'alarme est arrivée avec ${delaySec.toInt()} secondes de retard.") {
            pending.finish()
        }
    }

    private fun postNotification(ctx: Context, delaySec: Double) {
        ensureChannel(ctx)
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Cairn : test d'alarme")
            .setContentText("Déclenchée avec %.1f s de retard".format(Locale.FRANCE, delaySec))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(1001, notif)
        } catch (e: SecurityException) {
            DiagStore.log(ctx, "Notification refusée (permission manquante)")
        }
    }

    private fun speak(ctx: Context, text: String, onDone: () -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        val audio = ctx.getSystemService(AudioManager::class.java)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs)
            .build()
        var tts: TextToSpeech? = null
        var finished = false
        fun finish(reason: String) {
            if (finished) return
            finished = true
            audio.abandonAudioFocusRequest(focus)
            tts?.shutdown()
            DiagStore.log(ctx, "Voix : $reason")
            onDone()
        }
        // goAsync laisse ~10 s : on coupe proprement avant.
        handler.postDelayed({ finish("délai dépassé") }, 9_000)

        tts = TextToSpeech(ctx) { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null) {
                finish("moteur TTS indisponible")
                return@TextToSpeech
            }
            engine.language = Locale.FRANCE
            engine.setAudioAttributes(attrs)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { handler.post { finish("annonce lue") } }
                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) { handler.post { finish("erreur de lecture") } }
            })
            audio.requestAudioFocus(focus)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "cairn-test")
        }
    }

    companion object {
        const val CHANNEL_ID = "cairn_diag"
        const val EXTRA_SCHEDULED_AT = "scheduled_at"
        const val KEY_SCHEDULED_AT = "alarm_scheduled_at"
        const val KEY_FIRED_AT = "alarm_fired_at"
        const val KEY_DELAY = "alarm_delay_s"

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Tests Cairn", NotificationManager.IMPORTANCE_HIGH)
                )
            }
        }

        fun canScheduleExact(ctx: Context): Boolean {
            val am = ctx.getSystemService(AlarmManager::class.java)
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        }

        /** Programme l'alarme de test dans [minutes] minutes. Retourne false si l'alarme exacte est interdite. */
        fun schedule(ctx: Context, minutes: Int): Boolean {
            if (!canScheduleExact(ctx)) return false
            val at = System.currentTimeMillis() + minutes * 60_000L
            val intent = Intent(ctx, AlarmTestReceiver::class.java).putExtra(EXTRA_SCHEDULED_AT, at)
            val pi = PendingIntent.getBroadcast(
                ctx, 1000 + minutes, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            ctx.getSystemService(AlarmManager::class.java)
                .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            DiagStore.putLong(ctx, KEY_SCHEDULED_AT, at)
            DiagStore.putLong(ctx, KEY_FIRED_AT, 0L)
            DiagStore.putString(ctx, KEY_DELAY, null)
            DiagStore.log(ctx, "Alarme programmée pour ${DiagStore.formatTime(at)}")
            return true
        }
    }
}
