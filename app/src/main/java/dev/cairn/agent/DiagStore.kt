package dev.cairn.agent

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Petit stockage clé/valeur pour garder les résultats des tests entre deux ouvertures de l'app. */
object DiagStore {
    private const val PREFS = "cairn_diag"
    private const val LOG_KEY = "log"
    private const val LOG_MAX_LINES = 40

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun putString(ctx: Context, key: String, value: String?) =
        prefs(ctx).edit().putString(key, value).apply()

    fun getString(ctx: Context, key: String): String? = prefs(ctx).getString(key, null)

    fun putLong(ctx: Context, key: String, value: Long) =
        prefs(ctx).edit().putLong(key, value).apply()

    fun getLong(ctx: Context, key: String): Long = prefs(ctx).getLong(key, 0L)

    fun increment(ctx: Context, key: String) = putLong(ctx, key, getLong(ctx, key) + 1)

    fun log(ctx: Context, line: String) {
        val stamped = "${formatTime(System.currentTimeMillis())}  $line"
        val lines = (getString(ctx, LOG_KEY)?.lines() ?: emptyList()) + stamped
        putString(ctx, LOG_KEY, lines.takeLast(LOG_MAX_LINES).joinToString("\n"))
    }

    fun logText(ctx: Context): String = getString(ctx, LOG_KEY) ?: ""

    fun formatTime(millis: Long): String =
        SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date(millis))
}
