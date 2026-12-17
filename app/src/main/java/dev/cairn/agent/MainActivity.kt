package dev.cairn.agent

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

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
                Surface(Modifier.fillMaxSize()) {
                    // key(refresh) force une relecture de tous les états au retour dans l'app.
                    androidx.compose.runtime.key(refresh) {
                        DiagnosticScreen(refresh) { refresh++ }
                    }
                }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticScreen(refresh: Int, onChanged: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun toast(msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    fun open(intent: Intent) = runCatching { ctx.startActivity(intent) }.onFailure { toast("Écran introuvable sur ce téléphone") }

    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onChanged() }
    val pickVault = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            ctx.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            DiagStore.putString(ctx, Checks.KEY_VAULT_URI, uri.toString())
            DiagStore.log(ctx, "Vault choisi")
        }
        onChanged()
    }


    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Cairn · diagnostic", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(Checks.deviceInfo(ctx), style = MaterialTheme.typography.bodySmall)

        Section("1. Prérequis", buildString {
            append("Notifications : ${if (Checks.notificationsAllowed(ctx)) "OK" else "refusées"}\n")
            append("Batterie non restreinte : ${if (Checks.batteryUnrestricted(ctx)) "OK" else "non"}\n")
            append("Alarmes exactes : ${if (AlarmTestReceiver.canScheduleExact(ctx)) "OK" else "non autorisées"}")
        }) {
            if (Build.VERSION.SDK_INT >= 33) {
                OutlinedButton({ notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Notifications") }
            }
            OutlinedButton({
                open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            }) { Text("Batterie") }
            if (Build.VERSION.SDK_INT >= 31) {
                OutlinedButton({
                    open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                }) { Text("Alarmes exactes") }
            }
        }

        Section(
            "2. Alarme exacte + voix",
            Checks.alarmStatus(ctx) + "\nLance un test, verrouille le téléphone et attends l'annonce vocale (mets de la musique pour tester l'atténuation)."
        ) {
            listOf(1, 10, 30).forEach { min ->
                Button({
                    if (AlarmTestReceiver.schedule(ctx, min)) toast("Alarme dans $min min. Verrouille le téléphone.")
                    else toast("Autorise d'abord les alarmes exactes")
                    onChanged()
                }) { Text("Dans $min min") }
            }
        }

        Section("3. Vault Obsidian", Checks.vaultStatus(ctx)) {
            OutlinedButton({ pickVault.launch(null) }) { Text("Choisir le vault") }
            OutlinedButton({
                val name = Checks.vaultName(ctx)
                if (name == null) toast("Choisis d'abord le vault")
                else open(Intent(Intent.ACTION_VIEW, Uri.parse("obsidian://open?vault=" + Uri.encode(name))))
            }) { Text("Ouvrir Obsidian") }
            Button({
                Checks.writeTestNote(ctx)
                    .onSuccess { toast("Note écrite : $it. Vérifie dans Obsidian.") }
                    .onFailure { toast("Échec : ${it.message}") }
                onChanged()
            }) { Text("Écrire une note test") }
        }

        Section("4. Lecture des notifications", Checks.notifStatus(ctx)) {
            OutlinedButton({ open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) { Text("Autoriser") }
        }

        Section("5. Temps d'écran", Checks.usageStatus(ctx)) {
            OutlinedButton({ open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Autoriser") }
        }

        Section("Rapport", "Copie le rapport et colle-le dans le fil Claude.") {
            Button({
                val cm = ctx.getSystemService(ClipboardManager::class.java)
                cm.setPrimaryClip(ClipData.newPlainText("Rapport Cairn", Checks.report(ctx)))
                toast("Rapport copié")
            }) { Text("Copier le rapport") }
        }

        Text("Journal", fontWeight = FontWeight.Bold)
        Text(DiagStore.logText(ctx).ifEmpty { "(vide)" }, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, status: String, actions: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(status, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}
