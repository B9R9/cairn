package dev.cairn.agent.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.cairn.agent.AlarmTestReceiver

class MainActivity : ComponentActivity() {

    /** Incrémenté à chaque retour dans l'app pour relire l'état des tests. */
    private var refresh by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlarmTestReceiver.ensureChannel(this)
        handleAlarmExtra(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CairnShell(refresh) { refresh++ }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlarmExtra(intent)
        refresh++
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
