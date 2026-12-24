package dev.cairn.agent.domains.departure

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Récepteur des alarmes de départ : déclenche l'énoncé TTS du jalon. */
class VoiceReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val planId = intent.getLongExtra(DepartureAlarmScheduler.EXTRA_PLAN_ID, -1L)
        val stage = departureStage(intent.getStringExtra(DepartureAlarmScheduler.EXTRA_STAGE)) ?: return
        if (planId == -1L) return

        val app = context.applicationContext
        try {
            app.startForegroundService(
                Intent(app, VoiceSpeakerService::class.java)
                    .putExtra(VoiceSpeakerService.EXTRA_PLAN_ID, planId)
                    .putExtra(VoiceSpeakerService.EXTRA_STAGE, stage.name)
            )
        } catch (e: IllegalStateException) {
            // Sans alarme exacte, Android peut interdire un service lancé en arrière-plan.
            Log.w("Cairn", "Annonce vocale refusée par Android", e)
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    CairnDatabase.get(app).departurePlanDao().byId(planId)
                        ?.takeIf { it.active }
                        ?.let { DepartureAlert.show(app, it, stage) }
                } finally {
                    pending.finish()
                }
            }
        }
    }
}

internal fun departureStage(name: String?): DepartureAlarmScheduler.Stage? =
    DepartureAlarmScheduler.Stage.entries.firstOrNull { it.name == name }
