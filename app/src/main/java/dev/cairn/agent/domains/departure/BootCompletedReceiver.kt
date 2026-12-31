package dev.cairn.agent.domains.departure

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.cairn.agent.app.CairnApp
import dev.cairn.agent.shared.db.CairnDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reprogramme les départs actifs et les rappels des apps après redémarrage du téléphone. */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ManageDepartures(app, CairnDatabase.get(app)).restoreAfterBoot()
                (app as? CairnApp)?.scheduleModules()
            } finally {
                pending.finish()
            }
        }
    }
}
