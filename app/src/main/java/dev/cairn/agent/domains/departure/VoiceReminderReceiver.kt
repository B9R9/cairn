package dev.cairn.agent.domains.departure

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Réceptsur des alarmes de départ : déclenche l'énoncé TTS du jalon. */
class VoiceReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val planId = intent.getLongExtra(DepartureAlarmScheduler.EXTRA_PLAN_ID, -1L)
        val stage = intent.getStringExtra(DepartureAlarmScheduler.EXTRA_STAGE) ?: return
        val label = intent.getStringExtra(DepartureAlarmScheduler.EXTRA_LABEL) ?: "Départ"
        val checklistCsv = intent.getStringExtra(DepartureAlarmScheduler.EXTRA_CHECKLIST_CSV) ?: ""

        if (planId == -1L) return

        // Lancer le service TTS en premier plan
        val serviceIntent = Intent(context, VoiceSpeakerService::class.java).apply {
            putExtra(VoiceSpeakerService.EXTRA_PLAN_ID, planId)
            putExtra(VoiceSpeakerService.EXTRA_STAGE, stage)
            putExtra(VoiceSpeakerService.EXTRA_LABEL, label)
            putExtra(VoiceSpeakerService.EXTRA_CHECKLIST_CSV, checklistCsv)
        }
        context.startForegroundService(serviceIntent)
    }
}
