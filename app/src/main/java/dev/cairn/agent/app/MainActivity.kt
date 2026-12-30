package dev.cairn.agent.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.cairn.agent.AlarmTestReceiver
import dev.cairn.agent.domains.brainstorm.ACTION_BRAINSTORM
import dev.cairn.agent.domains.capture.ACTION_CAPTURE
import dev.cairn.agent.domains.focus.FocusSchedule

class MainActivity : ComponentActivity() {

    /** Incrémenté à chaque retour dans l'app pour relire l'état des tests. */
    private var refresh by mutableIntStateOf(0)

    /** Incrémenté à chaque demande de capture (tuile rapide). */
    private var captureRequest by mutableIntStateOf(0)

    /** Incrémenté à chaque appui sur la notification d'écoute. */
    private var brainstormRequest by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlarmTestReceiver.ensureChannel(this)
        FocusSchedule.ensure(this)
        handleAlarmExtra(intent)
        handleAction(intent)
        // Parler ou retrouver une séance depuis un raccourci ne doit pas attendre.
        val animateLaunch = savedInstanceState == null && captureRequest == 0 && brainstormRequest == 0
        setContent {
            val look by (application as CairnApp).looks.look.collectAsState()
            CairnTheme(look, rememberNow(refresh)) {
                WithLaunchScreen(animateLaunch) {
                    CairnShell(refresh, captureRequest, brainstormRequest) { refresh++ }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlarmExtra(intent)
        handleAction(intent)
        refresh++
    }

    private fun handleAction(intent: Intent?) {
        if (intent?.action == ACTION_CAPTURE) {
            intent.action = null // Une rotation d'écran ne doit pas rejouer la demande.
            captureRequest++
        }
        if (intent?.action == ACTION_BRAINSTORM) {
            intent.action = null
            brainstormRequest++
        }
    }

    /** Permet de lancer un test depuis un ordinateur : `am start ... --ei alarm_minutes 30`. */
    private fun handleAlarmExtra(intent: Intent?) {
        val minutes = intent?.getIntExtra("alarm_minutes", 0) ?: 0
        if (minutes > 0) {
            intent?.removeExtra("alarm_minutes")
            AlarmTestReceiver.schedule(this, minutes)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh++
    }
}
