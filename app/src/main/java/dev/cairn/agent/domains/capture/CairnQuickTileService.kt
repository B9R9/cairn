package dev.cairn.agent.domains.capture

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import dev.cairn.agent.app.MainActivity

/** Action d'intent qui ouvre l'app directement sur la capture. */
const val ACTION_CAPTURE = "dev.cairn.agent.action.CAPTURE"

/** Tuile des réglages rapides : un tap ouvre la capture. */
class CairnQuickTileService : TileService() {
    override fun onClick() {
        if (isLocked) unlockAndRun(::openCapture) else openCapture()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openCapture() {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(ACTION_CAPTURE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
