package dev.cairn.agent.domains.departure

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import dev.cairn.agent.shared.db.CairnDatabase
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Service premier plan qui énonce le rappel de départ via TTS avec ducking audio. */
class VoiceSpeakerService : Service() {

    private class Reminder(val plan: DeparturePlanEntity, val stage: DepartureAlarmScheduler.Stage)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { finish(spoken = false) }

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(audioAttributes)
        .build()

    private lateinit var audioManager: AudioManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var current: Reminder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        // Le téléphone peut se rendormir dès la fin du récepteur d'alarme, avant que la voix soit prête.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cairn:departure")
            .apply { setReferenceCounted(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Rappels de départ", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NOTIFICATION_ID,
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Cairn : rappel de départ")
                .setSmallIcon(android.R.drawable.stat_notify_more)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build(),
        )
        wakeLock.acquire(TIMEOUT_MS + 5_000)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, TIMEOUT_MS)

        val planId = intent?.getLongExtra(EXTRA_PLAN_ID, -1L) ?: -1L
        val stage = departureStage(intent?.getStringExtra(EXTRA_STAGE))
        scope.launch {
            val plan = CairnDatabase.get(this@VoiceSpeakerService).departurePlanDao().byId(planId)
            if (plan == null || !plan.active || stage == null) {
                if (current == null) stopSelf()
                return@launch
            }
            // Deux départs au même moment : le premier reste au moins affiché.
            current?.let { DepartureAlert.show(this@VoiceSpeakerService, it.plan, it.stage) }
            current = Reminder(plan, stage)
            if (tts == null) startTts() else if (ttsReady) speak()
        }
        return START_NOT_STICKY
    }

    private fun startTts() {
        tts = TextToSpeech(this) { status ->
            handler.post { if (status == TextToSpeech.SUCCESS) onTtsReady() else finish(spoken = false) }
        }
    }

    private fun onTtsReady() {
        val engine = tts ?: return
        engine.language = Locale.FRANCE
        engine.setAudioAttributes(audioAttributes)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) = ended(utteranceId, spoken = true)

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) = ended(utteranceId, spoken = false)
        })
        ttsReady = true
        speak()
    }

    /** Ignore la fin d'une annonce remplacée par une plus récente. */
    private fun ended(utteranceId: String?, spoken: Boolean) {
        handler.post { if (utteranceId == current?.utteranceId()) finish(spoken) }
    }

    private fun speak() {
        val reminder = current ?: return
        audioManager.requestAudioFocus(focusRequest)
        val message = departureMessage(reminder.plan, reminder.stage)
        val result = tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, reminder.utteranceId())
        if (result != TextToSpeech.SUCCESS) finish(spoken = false)
    }

    private fun Reminder.utteranceId() = "${plan.id}-${stage.name}"

    /** Fin unique : succès, erreur ou délai dépassé. Le focus audio est rendu dans [onDestroy]. */
    private fun finish(spoken: Boolean) {
        val reminder = current
        current = null
        handler.removeCallbacks(timeout)
        if (reminder == null) {
            stopSelf()
            return
        }
        if (!spoken) DepartureAlert.show(this, reminder.plan, reminder.stage)
        scope.launch {
            if (reminder.stage == DepartureAlarmScheduler.Stage.FINAL) {
                CairnDatabase.get(this@VoiceSpeakerService).departurePlanDao().setActive(reminder.plan.id, false)
            }
            if (current == null) stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        audioManager.abandonAudioFocusRequest(focusRequest)
        tts?.stop()
        tts?.shutdown()
        if (wakeLock.isHeld) wakeLock.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "cairn_departure"
        const val NOTIFICATION_ID = 9101
        const val EXTRA_PLAN_ID = "plan_id"
        const val EXTRA_STAGE = "stage"
        private const val TIMEOUT_MS = 30_000L
    }
}
