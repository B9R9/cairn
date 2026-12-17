package dev.cairn.agent

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import androidx.core.app.NotificationManagerCompat
import androidx.documentfile.provider.DocumentFile
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Toutes les vérifications du diagnostic, sans UI, pour pouvoir aussi générer un rapport texte. */
object Checks {
    const val KEY_VAULT_URI = "vault_uri"
    const val KEY_VAULT_LAST_NOTE = "vault_last_note"

    fun deviceInfo(ctx: Context): String {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val gb = 1024.0 * 1024 * 1024
        return "%s %s, Android %s (API %d)\nRAM totale %.1f Go, disponible %.1f Go, ABI %s".format(
            Locale.FRANCE, Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
            mem.totalMem / gb, mem.availMem / gb, Build.SUPPORTED_ABIS.firstOrNull() ?: "?"
        )
    }

    fun notificationsAllowed(ctx: Context) = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    fun batteryUnrestricted(ctx: Context): Boolean =
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

    fun alarmStatus(ctx: Context): String {
        val scheduled = DiagStore.getLong(ctx, AlarmTestReceiver.KEY_SCHEDULED_AT)
        val fired = DiagStore.getLong(ctx, AlarmTestReceiver.KEY_FIRED_AT)
        val delay = DiagStore.getString(ctx, AlarmTestReceiver.KEY_DELAY)
        return when {
            scheduled == 0L -> "Aucun test lancé"
            fired == 0L && System.currentTimeMillis() < scheduled -> "En attente : prévue à ${DiagStore.formatTime(scheduled)}"
            fired == 0L -> "ÉCHEC : prévue à ${DiagStore.formatTime(scheduled)}, jamais déclenchée"
            else -> "OK : déclenchée à ${DiagStore.formatTime(fired)}, retard $delay s"
        }
    }

    fun vaultUri(ctx: Context): Uri? = DiagStore.getString(ctx, KEY_VAULT_URI)?.let(Uri::parse)

    fun vaultName(ctx: Context): String? =
        vaultUri(ctx)?.let { DocumentFile.fromTreeUri(ctx, it)?.name }

    fun vaultStatus(ctx: Context): String {
        val uri = vaultUri(ctx) ?: return "Aucun dossier choisi"
        val stillGranted = ctx.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        val name = DocumentFile.fromTreeUri(ctx, uri)?.name ?: "?"
        val last = DiagStore.getString(ctx, KEY_VAULT_LAST_NOTE)
        return buildString {
            append("Dossier : $name")
            append(if (stillGranted) " (accès conservé)" else " (ACCÈS PERDU)")
            if (last != null) append("\nDernière note : $last")
        }
    }

    /** Écrit une note horodatée dans « 00 - Inbox/ » du vault, comme le fera Cairn. */
    fun writeTestNote(ctx: Context): Result<String> = runCatching {
        val root = vaultUri(ctx)?.let { DocumentFile.fromTreeUri(ctx, it) }
            ?: error("Choisis d'abord le dossier du vault")
        val inbox = root.findFile("00 - Inbox") ?: root.createDirectory("00 - Inbox")
            ?: error("Impossible de créer 00 - Inbox")
        val now = Date()
        val name = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.FRANCE).format(now) + " - Cairn.md"
        // octet-stream : le fournisseur garde le nom tel quel (pas de « .md.md »).
        val file = inbox.createFile("application/octet-stream", name) ?: error("Création du fichier refusée")
        val body = """
            |---
            |source: cairn-diagnostic
            |created: ${SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.FRANCE).format(now)}
            |tags: [cairn, test]
            |---
            |
            |# Note de test Cairn
            |
            |Si tu lis ceci dans Obsidian, l'écriture dans le vault fonctionne.
            |""".trimMargin()
        ctx.contentResolver.openOutputStream(file.uri, "w")!!.use { it.write(body.toByteArray()) }
        val written = file.name ?: name
        DiagStore.putString(ctx, KEY_VAULT_LAST_NOTE, "00 - Inbox/$written")
        DiagStore.log(ctx, "Note écrite : 00 - Inbox/$written")
        written
    }

    fun notifListenerEnabled(ctx: Context): Boolean {
        if (NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)) return true
        // Repli : lecture directe du réglage système.
        val raw = android.provider.Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
        return raw?.split(":")?.any { it.startsWith(ctx.packageName + "/") } == true
    }

    fun notifStatus(ctx: Context): String {
        if (!notifListenerEnabled(ctx)) return "Accès non accordé"
        val count = DiagStore.getLong(ctx, CairnNotifListener.KEY_COUNT)
        val lastPkg = DiagStore.getString(ctx, CairnNotifListener.KEY_LAST_PACKAGE)
        val lastAt = DiagStore.getLong(ctx, CairnNotifListener.KEY_LAST_AT)
        return if (count == 0L) "Accès OK, aucune notification reçue pour l'instant"
        else "Accès OK : $count notifications reçues, dernière de $lastPkg à ${DiagStore.formatTime(lastAt)}"
    }

    fun usageAllowed(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        // Sur certains appareils, l'accès accordé remonte MODE_DEFAULT : il faut alors lire la permission.
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            ctx.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun usageStatus(ctx: Context): String {
        if (!usageAllowed(ctx)) return "Accès non accordé"
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val stats = usm.queryAndAggregateUsageStats(start, System.currentTimeMillis())
        val top = stats.values
            .filter { it.totalTimeInForeground > 60_000 }
            .sortedByDescending { it.totalTimeInForeground }
            .take(5)
        if (top.isEmpty()) return "Accès OK, pas encore de données aujourd'hui"
        val pm = ctx.packageManager
        return "Aujourd'hui :\n" + top.joinToString("\n") { s ->
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(s.packageName, 0)).toString()
            }.getOrDefault(s.packageName)
            "• $label : ${s.totalTimeInForeground / 60_000} min"
        }
    }

    fun report(ctx: Context): String = buildString {
        appendLine("Rapport diagnostic Cairn (${DiagStore.formatTime(System.currentTimeMillis())})")
        appendLine(deviceInfo(ctx))
        appendLine("Notifications autorisées : ${if (notificationsAllowed(ctx)) "oui" else "non"}")
        appendLine("Batterie non restreinte : ${if (batteryUnrestricted(ctx)) "oui" else "non"}")
        appendLine("Alarme exacte autorisée : ${if (AlarmTestReceiver.canScheduleExact(ctx)) "oui" else "non"}")
        appendLine("Alarme + voix : ${alarmStatus(ctx)}")
        appendLine("Vault Obsidian : ${vaultStatus(ctx)}")
        appendLine("Notifications : ${notifStatus(ctx)}")
        appendLine("Temps d'écran : ${usageStatus(ctx)}")
        appendLine()
        appendLine("Journal :")
        append(DiagStore.logText(ctx))
    }
}
