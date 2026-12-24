package dev.cairn.agent.domains.brainstorm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.cairn.agent.R
import dev.cairn.agent.app.CairnApp
import dev.cairn.agent.app.MainActivity

/** Garde le micro ouvert écran éteint, avec une notification permanente qui permet d'arrêter. */
class BrainstormService : Service(), ContinuousListener.Callbacks {
    private val session get() = (application as CairnApp).brainstorm
    private var listener: ContinuousListener? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0,
            )
        } catch (e: RuntimeException) { // Micro refusé, ou app passée en arrière-plan entre-temps.
            Log.w("Cairn", "Écoute impossible", e)
            end("Android a refusé l'accès au micro.")
            return START_NOT_STICKY
        }
        if (listener == null) listener = ContinuousListener(this, this).also { it.start() }
        return START_NOT_STICKY
    }

    override fun onListening() = session.onListening()
    override fun onPartial(text: String) = session.onPartial(text)
    override fun onSegment(text: String) = session.onSegment(text)
    override fun onLevel(level: Float) = session.onLevel(level)
    override fun onFailed(message: String) = end(message)
    override fun onModelMissing() = end("Le français n'est pas installé pour la dictée embarquée.", modelMissing = true)

    private fun end(message: String, modelMissing: Boolean = false) {
        session.onStopped(message, modelMissing)
        stopSelf()
    }

    override fun onDestroy() {
        listener?.release()
        listener = null
        if (session.state.value.isActive) session.onStopped()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle("Cairn écoute")
        .setContentText("Brainstorming en cours. Le son n'est pas enregistré.")
        .setSmallIcon(R.drawable.ic_brainstorm_mic)
        .setOngoing(true)
        .setUsesChronometer(true)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java)
                    .setAction(ACTION_BRAINSTORM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        )
        .addAction(
            0, "Arrêter",
            PendingIntent.getService(
                this, 0, Intent(this, BrainstormService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
            )
        )
        .build()
        .also { ensureChannel() }

    private fun ensureChannel() = getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(CHANNEL_ID, "Brainstorming", NotificationManager.IMPORTANCE_LOW)
    )

    companion object {
        private const val ACTION_STOP = "dev.cairn.agent.action.STOP_BRAINSTORM"
        private const val CHANNEL_ID = "cairn_brainstorm"
        private const val NOTIFICATION_ID = 9201

        /** App au premier plan et permission RECORD_AUDIO requises. */
        fun start(context: Context) {
            (context.applicationContext as CairnApp).brainstorm.begin()
            ContextCompat.startForegroundService(context, Intent(context, BrainstormService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BrainstormService::class.java))
        }
    }
}

/** Action d'intent qui ouvre l'app sur la séance en cours. */
const val ACTION_BRAINSTORM = "dev.cairn.agent.action.BRAINSTORM"
