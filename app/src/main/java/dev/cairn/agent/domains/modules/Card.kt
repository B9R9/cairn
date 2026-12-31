package dev.cairn.agent.domains.modules

import dev.cairn.agent.domains.items.Repeat
import dev.cairn.agent.domains.kitchen.decimal
import java.time.LocalDate
import org.json.JSONObject

/** LIST : un élément par ligne. */
internal enum class FieldKind { TEXT, LONG, NUMBER, DATE, CHOICE, STARS, PHONE, LIST }

internal class Field(
    val key: String, val label: String, val kind: FieldKind = FieldKind.TEXT,
    val options: List<String> = emptyList(), val unit: String = "",
)

/** Une sorte de fiche d'une app du catalogue. [id] est écrit dans les données : ne pas le changer. */
internal class CardType(
    val id: String,
    val label: String,
    val plural: String,
    val fields: List<Field> = emptyList(),
    val titleLabel: String = "Nom",
    /** Ce que veut dire la date de la fiche ; null : elle n'en a pas. */
    val due: String? = null,
    /** Combien de jours avant cette date la fiche apparaît dans Aujourd'hui. */
    val remindDays: Int = 0,
    val repeats: Boolean = false,
    /** La date revient d'elle-même, sans rien cocher : un anniversaire, le passage des poubelles. */
    val renews: Boolean = false,
    val checkable: Boolean = false,
    val photo: Boolean = false,
    /** Une seule fiche par nom : ce qu'on apprend ensuite la complète. */
    val unique: Boolean = false,
    /** Un ordre à exécuter ou un changement à faire, jamais gardé comme fiche. */
    val command: Boolean = false,
) {
    fun field(key: String) = fields.find { it.key == key }
}

/** Une fiche. [id] vaut 0 tant qu'elle n'est pas enregistrée. Les [values] sont en texte : 12.5, 2026-12-31. */
data class Card(
    val type: String,
    val title: String,
    val values: Map<String, String> = emptyMap(),
    val due: LocalDate? = null,
    val repeat: Repeat? = null,
    val notes: String = "",
    /** Nom du fichier dans le dossier privé des photos. */
    val photo: String? = null,
    val done: Boolean = false,
    val id: Long = 0,
    val createdAt: Long = 0,
) {
    operator fun get(key: String) = values[key].orEmpty()
    fun number(key: String): Double? = values[key]?.replace(',', '.')?.toDoubleOrNull()
    fun date(key: String): LocalDate? = values[key]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun list(key: String): List<String> = this[key].lines().map { it.trim() }.filter { it.isNotEmpty() }
    fun with(vararg changes: Pair<String, Any?>) =
        copy(values = (values + changes.associate { (key, value) -> key to asText(value) }).filterValues { it.isNotEmpty() })

    /** La prochaine date, même si celle enregistrée est passée. */
    fun nextDue(today: LocalDate): LocalDate? {
        val date = due ?: return null
        val rule = repeat ?: return date
        return if (date >= today || typeOf(type)?.renews != true) date else rule.next(date, today)
    }

    /** Ce que [other] apprend l'emporte ; le reste est gardé. */
    fun mergedWith(other: Card) = copy(
        values = values + other.values, due = other.due ?: due, repeat = other.repeat ?: repeat,
        notes = listOf(notes, other.notes).filter { it.isNotBlank() }.distinct().joinToString("\n"),
        photo = other.photo ?: photo, done = other.done || done,
    )

    fun toJson(): JSONObject = JSONObject().put("type", type).put("title", title).put("values", JSONObject(values as Map<*, *>))
        .put("due", due?.toString()).put("repeat", repeat?.toRule()).put("notes", notes).put("photo", photo).put("done", done)
        .put("id", id).put("createdAt", createdAt)

    companion object {
        /** Échoue si le texte ne vient pas de [toJson]. */
        fun fromJson(json: JSONObject): Card {
            val values = json.getJSONObject("values")
            return Card(
                json.getString("type"), json.getString("title"), values.keys().asSequence().associateWith { values.getString(it) },
                json.optString("due").ifEmpty { null }?.let(LocalDate::parse), Repeat.parse(json.optString("repeat").ifEmpty { null }),
                json.optString("notes"), json.optString("photo").ifEmpty { null }, json.optBoolean("done"),
                json.optLong("id"), json.optLong("createdAt"),
            )
        }
    }
}

private fun asText(value: Any?): String = when (value) {
    null -> ""
    is Double -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
    else -> value.toString().trim()
}

/** Une ligne sous le titre : les champs remplis, sans les longs textes. */
internal fun Card.line(today: LocalDate): String {
    val type = typeOf(type) ?: return ""
    val facts = type.fields.mapNotNull { field ->
        val value = this[field.key].ifEmpty { return@mapNotNull null }
        when (field.kind) {
            FieldKind.LONG -> null
            FieldKind.LIST -> list(field.key).joinToString(", ")
            FieldKind.STARS -> "★".repeat(value.toIntOrNull()?.coerceIn(0, 5) ?: 0)
            FieldKind.DATE -> date(field.key)?.let { "${field.label.lowercase()} ${shortDay(it, today)}" }
            FieldKind.NUMBER -> listOf(number(field.key)?.let(::decimal) ?: value, field.unit).filter { it.isNotEmpty() }.joinToString(" ")
            else -> value
        }
    }
    val date = nextDue(today)?.let { "${type.due ?: "Le"} : ${shortDay(it, today)}" }
    return (listOfNotNull(date, repeat?.label()) + facts).joinToString(" · ").ifEmpty { notes.lineSequence().first() }
}
