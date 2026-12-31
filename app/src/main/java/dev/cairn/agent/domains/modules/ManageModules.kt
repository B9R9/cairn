package dev.cairn.agent.domains.modules

import android.util.AtomicFile
import android.util.Log
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.FeedEntry
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Les apps du catalogue activées et toutes leurs fiches. Désactiver une app garde ses fiches. */
internal data class ModuleState(val apps: Set<MiniApp> = setOf(MiniApp.PEOPLE), val cards: List<Card> = emptyList()) {
    /** Les fiches des apps activées. */
    val active: List<Card> get() = cards.filter { moduleOf(it)?.app in apps }
    val modules: List<Module> get() = MODULES.filter { it.app in apps }
}

/** Un seul fichier privé, exclu des sauvegardes : une modification est enregistrée en entier ou pas du tout. */
internal class ModuleStore(private val target: File) {
    private val file = AtomicFile(target)

    fun load(): ModuleState? {
        val text = try {
            String(file.readFully())
        } catch (e: IOException) {
            return null
        }
        return try {
            decode(text)
        } catch (e: Exception) {
            Log.w("Cairn", "Fiches illisibles", e)
            // Mis de côté : la prochaine écriture effacerait tout.
            target.copyTo(File(target.path + ".illisible"), overwrite = true)
            null
        }
    }

    /** Renvoie faux si rien n'a été écrit. */
    fun save(state: ModuleState): Boolean {
        val out = try {
            file.startWrite()
        } catch (e: IOException) {
            Log.w("Cairn", "Fiches non enregistrées", e)
            return false
        }
        return try {
            out.write(encode(state).toByteArray())
            file.finishWrite(out)
            true
        } catch (e: IOException) {
            file.failWrite(out)
            Log.w("Cairn", "Fiches non enregistrées", e)
            false
        }
    }

    companion object {
        fun encode(state: ModuleState): String = JSONObject()
            .put("apps", JSONArray(state.apps.map { it.name })).put("cards", JSONArray(state.cards.map { it.toJson() })).toString()

        /** Échoue si le texte ne vient pas de [encode]. */
        fun decode(text: String): ModuleState {
            val json = JSONObject(text)
            val apps = json.getJSONArray("apps")
            val cards = json.getJSONArray("cards")
            return ModuleState(
                List(apps.length()) { apps.getString(it) }.mapNotNull { name -> MiniApp.entries.find { it.name == name } }.toSet(),
                List(cards.length()) { Card.fromJson(cards.getJSONObject(it)) },
            )
        }
    }
}

/** Ne s'utilise que depuis le thread principal. [onChange] : reprogrammer les rappels. */
internal class ManageModules(
    private val store: ModuleStore, private val onChange: () -> Unit = {}, private val now: () -> Long = System::currentTimeMillis,
) {
    /** [undo] : l'état à remettre. */
    data class Message(val text: String, val undo: ModuleState? = null)

    private val _state = MutableStateFlow(store.load() ?: ModuleState())
    val state: StateFlow<ModuleState> = _state.asStateFlow()
    private val _message = MutableStateFlow<Message?>(null)
    val message: StateFlow<Message?> = _message.asStateFlow()

    fun reader(view: ModuleView) = ModuleReader(state.value.modules, view)

    fun enable(app: MiniApp, on: Boolean) = change(state.value.copy(apps = if (on) state.value.apps + app else state.value.apps - app), null)

    /** Ajoute ou complète. Renvoie un message d'erreur, ou null. */
    fun add(card: Card, today: LocalDate = LocalDate.now()): String? = addAll(listOf(card), today)

    fun addAll(added: List<Card>, today: LocalDate = LocalDate.now()): String? {
        val names = added.map { it.title }.filter { it.isNotEmpty() }.distinct()
        val text = if (names.size == 1) "C'est noté : ${names.first()}." else "C'est noté."
        return if (change(added.fold(state.value.cards) { cards, card -> insert(card, cards, today) }, text)) null else FAILED
    }

    private fun insert(card: Card, cards: List<Card>, today: LocalDate): List<Card> {
        // Une fiche existante, complétée par une phrase.
        if (card.id != 0L && cards.any { it.id == card.id }) return cards.map { if (it.id == card.id) it.mergedWith(card) else it }
        val stored = moduleOf(card)?.store(card.copy(id = 0), cards, today) ?: return cards
        return stored.filter { typeOf(it.type)?.command != true }
    }

    /** Remplace des fiches existantes, telles que modifiées à l'écran ; les nouvelles sont ajoutées. */
    fun save(changed: List<Card>, text: String? = null, today: LocalDate = LocalDate.now()): String? {
        val done = changed.fold(state.value.cards) { cards, card ->
            if (card.id != 0L && cards.any { it.id == card.id }) cards.map { if (it.id == card.id) card else it } else insert(card, cards, today)
        }
        return if (change(done, text)) null else FAILED
    }

    fun check(card: Card, today: LocalDate = LocalDate.now()) {
        val current = state.value.cards.find { it.id == card.id } ?: return
        val next = moduleOf(current)?.checked(current, today) ?: return
        save(listOf(next), if (next.done || next.due == null || next.due == current.due) "Fait : ${card.title}." else "Prochaine fois : ${shortDay(next.due, today)}.")
    }

    fun remove(card: Card) { change(state.value.cards.filter { it.id != card.id }, "Supprimé : ${card.title}.") }

    fun undo() {
        val before = message.value?.undo ?: return
        // Les apps activées entre-temps le restent.
        if (change(before.copy(apps = state.value.apps), null)) _message.value = null
    }
    fun say(text: String) { _message.value = Message(text) }
    fun dismiss() { _message.value = null }

    private fun change(cards: List<Card>, text: String?): Boolean {
        var id = state.value.cards.maxOfOrNull { it.id } ?: 0
        return change(state.value.copy(cards = cards.map { if (it.id == 0L) it.copy(id = ++id, createdAt = now()) else it }), text)
    }

    private fun change(next: ModuleState, text: String?): Boolean {
        val before = state.value
        if (!store.save(next)) return false.also { _message.value = Message(FAILED) }
        _state.value = next
        _message.value = text?.let { Message(it, before) }
        onChange()
        return true
    }

    private companion object { const val FAILED = "Rien n'a pu être enregistré : le téléphone manque peut-être de place." }
}

/** Au-delà, une date passée ne rend plus service. */
private const val KEEP_DAYS = 30L

/** Les échéances des fiches, pour Aujourd'hui et l'agenda. */
internal fun reminders(cards: List<Card>, today: LocalDate, zone: ZoneId): List<FeedEntry> = cards.mapNotNull { card ->
    val type = typeOf(card.type)?.takeIf { it.due != null && !card.done } ?: return@mapNotNull null
    val due = card.nextDue(today) ?: return@mapNotNull null
    if (due < today.minusDays(KEEP_DAYS)) return@mapNotNull null
    FeedEntry.Reminder(card, due.atStartOfDay(zone).toInstant().toEpochMilli(), close = due <= today.plusDays(type.remindDays.toLong()))
}
