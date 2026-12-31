package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.departure.ParseDeparture
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.ItemSource
import dev.cairn.agent.domains.items.capitalized
import java.time.Clock
import java.time.LocalDateTime
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Consignes données au LLM. Il recopie le moment avec des mots : un petit modèle se trompe en calculant une date,
 * alors que [readTiming] sait le faire. Courtes, car le téléphone les relit à chaque phrase.
 */
internal val MODEL_INSTRUCTIONS = """
Tu ranges ce que dit une personne. Réponds seulement par une liste JSON, sans commentaire.
Chaque élément : {"type":"...","titre":"...","quand":"..."}
Types :
ACTION : chose à faire
RDV : rendez-vous ou rencontre
DEPART : heure à laquelle partir
COURSES : aliments ou produits à acheter, séparés par des virgules dans le titre
REPAS : plat à préparer
NOTE : information ou idée à garder
QUESTION : la personne demande une information
Règles :
- Un élément par demande. Des courses ensemble font un seul élément.
- Titre court, sans la date, mais avec les noms, les lieux et les codes. Ne laisse de côté aucun produit. Une action commence par un verbe à l'infinitif.
- « quand » : le moment dit par la personne, comme "demain à 14h", "lundi", "le 12 janvier à 9h", "tous les lundis". Vide si rien n'est dit. N'invente jamais de date ni d'heure.
- Rien à garder : [].
Exemple : « faudrait voir avec Paul pour la voiture demain, et y a plus de lait »
[{"type":"ACTION","titre":"Voir avec Paul pour la voiture","quand":"demain"},{"type":"COURSES","titre":"lait","quand":""}]
""".trim()

/** Transforme la réponse du LLM en propositions, comme celles des règles. */
internal class ReadModelReply(private val clock: Clock = Clock.systemDefaultZone()) {
    private val departures = ParseDeparture(ParseFrenchEvent(clock), clock)

    /** Null si la réponse n'a pas la forme demandée. */
    fun read(reply: String): Understood? {
        val entries = entries(reply) ?: return null
        val forms = mutableListOf<EntryForm>()
        var asks = false
        for (entry in entries) {
            val type = entry.optString("type").trim().uppercase()
            if (type == "QUESTION") { asks = true; continue }
            val title = text(entry, "titre")
            val kind = KINDS[type] ?: return null
            if (title.isNotEmpty()) forms += form(kind, title, text(entry, "quand"))
        }
        return Understood(forms, if (asks) listOf(Question.Unknown) else emptyList())
    }

    /** Le JSON arrive parfois entouré de texte, ou sans les crochets de la liste. */
    private fun entries(reply: String): List<JSONObject>? = try {
        val start = reply.indexOfFirst { it == '[' || it == '{' }
        when {
            start < 0 -> null
            reply[start] == '{' -> listOf(JSONObject(reply.substring(start, reply.lastIndexOf('}') + 1)))
            else -> JSONArray(reply.substring(start, reply.lastIndexOf(']') + 1)).let { all -> List(all.length(), all::getJSONObject) }
        }
    } catch (e: JSONException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    private fun text(entry: JSONObject, key: String) = if (entry.isNull(key)) "" else entry.optString(key).trim()

    private fun form(kind: EntryKind, title: String, moment: String): EntryForm {
        val timing = readTiming(moment, LocalDateTime.now(clock))
        // Un moment que Cairn ne sait pas lire reste visible, plutôt que de disparaître.
        val details = when {
            moment.isEmpty() -> ""
            timing.isEmpty -> moment
            timing.time == null -> timing.part.orEmpty()
            else -> ""
        }.capitalized()
        return when (kind) {
            EntryKind.SHOPPING -> EntryForm(kind, "Courses : $title")
            EntryKind.MEAL -> EntryForm(kind, "Repas : $title", date = timing.date)
            EntryKind.NOTE -> EntryForm(kind, title.capitalized(), moment.capitalized())
            else -> {
                val base = EntryForm(kind, title.capitalized(), details, date = timing.date, time = timing.time, source = ItemSource.MANUAL)
                when (kind) {
                    EntryKind.DEPARTURE -> base.withContext(departures.detectContext(title))
                    EntryKind.EVENT -> base.copy(repeat = timing.repeat, durationMin = timing.durationMin ?: base.durationMin)
                    else -> base.copy(repeat = timing.repeat)
                }
            }
        }
    }

    private companion object {
        val KINDS = mapOf(
            "ACTION" to EntryKind.ACTION, "RDV" to EntryKind.EVENT, "DEPART" to EntryKind.DEPARTURE, "DÉPART" to EntryKind.DEPARTURE,
            "COURSES" to EntryKind.SHOPPING, "REPAS" to EntryKind.MEAL, "NOTE" to EntryKind.NOTE,
        )
    }
}
