package dev.cairn.agent.domains.departure

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.IBinder
import android.os.Looper
import android.os.Handler
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/** Service premier plan qui énonce le rappel de départ via TTS avec ducking audio. */
class VoiceSpeakerService : Service(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var currentPlanId: Long = -1L
    private var currentStage: String = "FINAL"
    private var currentChecklistCsv: String = ""
    private var handler: Handler? = null
    private var timeoutRunnable: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(AudioManager::class.java)
        tts = TextToSpeech(this, this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val planId = intent?.getLongExtra(EXTRA_PLAN_ID, -1L) ?: -1L
        currentPlanId = planId
        currentStage = intent?.getStringExtra(EXTRA_STAGE) ?: "FINAL"
        currentChecklistCsv = intent?.getStringExtra(EXTRA_CHECKLIST_CSV) ?: ""

        if (planId == -1L) {
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Cairn — Rappel départ")
            .setContentText("Jalon $currentStage")
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        startForeground(NOTIFICATION_ID, notification)

        acquireAudioFocus()
        scheduleTimeout()

        return START_NOT_STICKY
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            releaseAudioFocus()
            stopSelf()
            return
        }
        tts?.language = Locale.FRANCE
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onDone(utteranceId: String?) {
                releaseAudioFocus()
                cancelTimeout()
                onSpeechDone()
            }
            override fun onError(utteranceId: String?) {
                releaseAudioFocus()
                cancelTimeout()
                stopSelf()
            }
            override fun onStart(utteranceId: String?) = Unit
        })

        val items = DepartureChecklists.fromCsv(currentChecklistCsv)
        val remaining = items.take(3).joinToString(", ")
        val message = buildMessage(currentStage, remaining)
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "cairn_departure")
    }

    private fun buildMessage(stage: String, items: String): String = when (stage) {
        "WAKE" -> "Départ dans 60 minutes. Pense à vérifier : $items."
        "PREP" -> "Départ dans 30 minutes. À préparer : $items."
        else -> "Départ dans 10 minutes. Derniers points : $items."
    }

    private fun acquireAudioFocus() {
        val am = audioManager ?: return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { }
            .build()
        am.requestAudioFocus(focusRequest!!)
    }

    private fun releaseAudioFocus() {
        val am = audioManager ?: return
        focusRequest?.let { am.abandonAudioFocusRequest(it) }
        focusRequest = null
    }

    private fun scheduleTimeout() {
        handler = Handler(Looper.getMainLooper())
        timeoutRunnable = Runnable {
            releaseAudioFocus()
            stopSelf()
        }
        handler?.postDelayed(timeoutRunnable!!, 15_000L)
    }

    private fun cancelTimeout() {
        timeoutRunnable?.let { handler?.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun onSpeechDone() {
        if (currentStage == "FINAL" && currentPlanId != -1L) {
            CoroutineScope(Dispatchers.IO).launch {
                CairnDatabase.get(this@VoiceSpeakerService)
                    .departurePlanDao().setActive(currentPlanId, false)
            }
        }
        stopSelf()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rappels de départ",
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onDestroy() {
        releaseAudioFocus()
        cancelTimeout()
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "cairn_departure"
        const val NOTIFICATION_ID = 9101
        const val EXTRA_PLAN_ID = "plan_id"
        const val EXTRA_STAGE = "stage"
        const val EXTRA_LABEL = "label"
        const val EXTRA_CHECKLIST_CSV = "checklist_csv"
    }
}
