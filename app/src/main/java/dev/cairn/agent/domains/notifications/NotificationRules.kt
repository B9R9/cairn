package dev.cairn.agent.domains.notifications

import dev.cairn.agent.domains.apps.MiniApp
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Un rappel que Cairn a affiché. [card] : la fiche à rouvrir. */
internal data class Received(val at: LocalDateTime, val app: MiniApp, val title: String, val text: String, val card: Long)

/** Ce que la personne accepte de recevoir de ses apps. */
internal data class NotificationRules(
    val muted: Set<MiniApp> = emptySet(),
    val quiet: Boolean = false, val from: LocalTime = LocalTime.of(22, 0), val until: LocalTime = LocalTime.of(7, 0),
    /** Du plus récent au plus ancien. */
    val received: List<Received> = emptyList(),
) {
    fun rings(app: MiniApp) = app !in muted

    /** Pendant les heures calmes, un rappel attend leur fin. Un médicament, lui, garde son heure. */
    fun moment(at: LocalDateTime, app: MiniApp): LocalDateTime {
        if (!quiet || from == until || app == MiniApp.HEALTH) return at
        val time = at.toLocalTime()
        return when {
            from < until -> if (time >= from && time < until) at.toLocalDate().atTime(until) else at
            time >= from -> at.toLocalDate().plusDays(1).atTime(until)
            time < until -> at.toLocalDate().atTime(until)
            else -> at
        }
    }

    fun toJson(): String = JSONObject().put("muted", JSONArray(muted.map { it.name })).put("quiet", quiet).put("from", from.toString()).put("until", until.toString())
        .put("received", JSONArray(received.map { JSONObject().put("at", it.at.toString()).put("app", it.app.name).put("title", it.title).put("text", it.text).put("card", it.card) })).toString()

    companion object {
        /** Échoue si le texte ne vient pas de [toJson]. */
        fun fromJson(text: String): NotificationRules {
            val json = JSONObject(text)
            fun app(name: String) = MiniApp.entries.find { it.name == name }
            val muted = json.getJSONArray("muted")
            val received = json.getJSONArray("received")
            return NotificationRules(
                List(muted.length()) { muted.getString(it) }.mapNotNull(::app).toSet(), json.getBoolean("quiet"), LocalTime.parse(json.getString("from")), LocalTime.parse(json.getString("until")),
                List(received.length()) { received.getJSONObject(it) }.mapNotNull { one ->
                    Received(LocalDateTime.parse(one.getString("at")), app(one.getString("app")) ?: return@mapNotNull null, one.getString("title"), one.getString("text"), one.getLong("card"))
                },
            )
        }
    }
}

/** Garde les réglages et les derniers rappels reçus dans [file]. [onChange] : reprogrammer la prochaine alarme. */
internal class ManageNotifications(private val file: File, private val onChange: () -> Unit = {}) {
    private val _rules = MutableStateFlow(runCatching { NotificationRules.fromJson(file.readText()) }.getOrDefault(NotificationRules()))
    val rules: StateFlow<NotificationRules> = _rules.asStateFlow()

    fun ring(app: MiniApp, on: Boolean) = change(rules.value.let { it.copy(muted = if (on) it.muted - app else it.muted + app) })
    fun quiet(on: Boolean) = change(rules.value.copy(quiet = on))
    fun hours(from: LocalTime, until: LocalTime) = change(rules.value.copy(from = from, until = until))
    fun clear() = keep(rules.value.copy(received = emptyList()))
    fun record(one: Received) = keep(rules.value.let { it.copy(received = (listOf(one) + it.received).take(KEPT)) })

    private fun change(next: NotificationRules) { keep(next); onChange() }
    private fun keep(next: NotificationRules) {
        _rules.value = next
        // Sans place sur le téléphone, le réglage vaut au moins jusqu'à la fermeture de l'app.
        runCatching { file.writeText(next.toJson()) }
    }

    private companion object { const val KEPT = 40 }
}
