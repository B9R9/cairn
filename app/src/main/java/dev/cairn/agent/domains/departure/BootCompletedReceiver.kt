package dev.cairn.agent.domains.departure

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reprogramme les départs actifs après redémarrage du téléphone. */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            val db = CairnDatabase.get(context)
            val dao = db.departurePlanDao()
            val scheduler = DepartureAlarmScheduler(context)

            val now = System.currentTimeMillis()
            val activePlans = dao.active()
            for (plan in activePlans) {
                if (plan.departureTimeMillis > now) {
                    scheduler.schedule(plan)
                } else {
                    // Départ expiré pendant l'extinction : on le désactive
                    dao.setActive(plan.id, false)
                    scheduler.cancel(plan)
                }
            }
        }
    }
}
