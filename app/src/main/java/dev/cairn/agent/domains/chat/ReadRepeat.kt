package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.items.Repeat
import dev.cairn.agent.domains.items.RepeatUnit
import java.time.DayOfWeek

/** « tous les lundis matin » : le rythme, et le moment de la journée s'il est dit. */
internal data class SaidRepeat(val repeat: Repeat, val range: IntRange, val part: String? = null)

private val I = RegexOption.IGNORE_CASE
private const val DAY_NAMES = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
private const val DAY = "(?:$DAY_NAMES)s?"
private const val ALL = "(?:tous les|toutes les|chaque)"
private const val PARTS = "matins?|matinées?|midis?|après-midis?|aprems?|soirs?|soirées?|nuits?"
private const val PART = "(?: (?:au |le |en )?($PARTS))?"
private const val DAY_LIST = "$DAY(?:(?:, ?| et | ou )(?:(?:$ALL|les?) )?$DAY)*"
private const val EACH_MONTH = "(?:du|de chaque|de tous les|tous les|chaque) mois(?! prochain| dernier)"

private class Form(pattern: String, val read: (List<String>) -> Pair<Repeat, String?>?) {
    val regex = Regex("$START$pattern$END", I)
}

private fun days(text: String) = Regex(DAY_NAMES, I).findAll(text).map { DayOfWeek.of(DAY_NAMES.split('|').indexOf(it.value.lowercase()) + 1) }.toSet()

private fun nth(text: String): Int? = when (text.lowercase()) {
    "premier", "1er" -> 1
    "deuxième", "2e", "2ème", "second" -> 2
    "troisième", "3e", "3ème" -> 3
    "quatrième", "4e", "4ème" -> 4
    "dernier" -> -1
    else -> null
}

private fun every(count: Int, name: String): Repeat? {
    val unit = name.lowercase()
    if (count !in 1..99) return null
    return when {
        // Quinze jours, c'est deux semaines, pas un rythme qui glisse.
        unit.startsWith("jour") && count % 7 == 0 -> Repeat(RepeatUnit.WEEK, count / 7)
        unit.startsWith("jour") && count == 15 -> Repeat(RepeatUnit.WEEK, 2)
        unit.startsWith("jour") -> Repeat(RepeatUnit.DAY, count)
        unit.startsWith("sem") -> Repeat(RepeatUnit.WEEK, count)
        unit.startsWith("mois") -> Repeat(RepeatUnit.MONTH, count)
        unit.startsWith("trim") -> Repeat(RepeatUnit.MONTH, 3 * count)
        else -> Repeat(RepeatUnit.YEAR, count)
    }
}

private val DAILY = Repeat(RepeatUnit.DAY)
private val WORK = Repeat(RepeatUnit.WEEK, days = Repeat.WORKDAYS)

/** Du plus précis au plus général : le premier qui convient l'emporte. */
private val FORMS = listOf(
    Form("(?:$ALL|les?) (premier|1er|deuxième|2e|2ème|second|troisième|3e|3ème|quatrième|4e|4ème|dernier)s? ($DAY) $EACH_MONTH") {
        Repeat(RepeatUnit.MONTH, days = days(it[2]), nth = nth(it[1])) to null
    },
    Form("(?:à |en )?(?:(?:chaque|toutes les) fins? de|(?:la )?fin de chaque) mois") { Repeat(RepeatUnit.MONTH, monthDay = -1) to null },
    Form("(?:$ALL (\\d{1,2}|1er|premier) $EACH_MONTH|le (\\d{1,2}|1er|premier) (?:de chaque|de tous les|tous les|chaque) mois)") {
        val day = it[1].ifEmpty { it[2] }
        (day.toIntOrNull() ?: 1).takeIf { n -> n in 1..31 }?.let { n -> Repeat(RepeatUnit.MONTH, monthDay = n) to null }
    },
    Form("$ALL jours? (?:de (?:la )?semaine|ouvrés?|ouvrables?|sauf (?:le |les )?week[- ]?ends?|du lundi au vendredi)$PART") { WORK to it[1] },
    Form("$ALL week[- ]?ends?") { Repeat(RepeatUnit.WEEK, days = setOf(DayOfWeek.SATURDAY)) to null },
    Form("un ($DAY) sur (deux|2|trois|3|quatre|4)") { Repeat(RepeatUnit.WEEK, number(it[2])!!, days(it[1])) to null },
    Form("un week[- ]?end sur (deux|2|trois|3)") { Repeat(RepeatUnit.WEEK, number(it[1])!!, setOf(DayOfWeek.SATURDAY)) to null },
    Form("une? (jour|semaine|mois|année|an) sur (deux|2|trois|3|quatre|4)") { every(number(it[2])!!, it[1])?.let { r -> r to null } },
    // « tous les lundis et jeudis soir »
    Form("(?:$ALL ($DAY_LIST)|les ((?:$DAY_NAMES)s(?:(?:, ?| et )(?:les )?(?:$DAY_NAMES)s)*))$PART") {
        Repeat(RepeatUnit.WEEK, days = days(it[1] + " " + it[2])) to it[3]
    },
    Form("(?:tous les|toutes les) (\\d{1,2}|$NUMBER) (jours|semaines|mois|ans|années|trimestres)") { every(number(it[1]) ?: 0, it[2])?.let { r -> r to null } },
    Form("(?:(?:une|1) fois (?:par|tous les|toutes les)|$ALL) (jour|semaine|mois|an|année|trimestre)s?$PART") { every(1, it[1])?.let { r -> r to it[2] } },
    Form("$ALL ($PARTS)") { DAILY to it[1] },
)

/** Le rythme dit dans [text], ou null. */
internal fun readRepeat(text: String): SaidRepeat? {
    for (form in FORMS) {
        val match = form.regex.find(text) ?: continue
        val (repeat, part) = form.read(match.groupValues) ?: continue
        return SaidRepeat(repeat, match.range, part?.ifEmpty { null })
    }
    return null
}
