package dev.cairn.agent.domains.items

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class RepeatUnit(internal val frequency: String) { DAY("DAILY"), WEEK("WEEKLY"), MONTH("MONTHLY"), YEAR("YEARLY") }

/** Répétition d'une tâche ou d'un rendez-vous. [toRule] est le format de l'agenda Android (RRULE). */
data class Repeat(
    val unit: RepeatUnit,
    /** 2 : une fois sur deux. */
    val every: Int = 1,
    /** Jours d'une semaine, ou le jour visé par [nth]. */
    val days: Set<DayOfWeek> = emptySet(),
    /** « le premier lundi du mois » : 1 ; le dernier : -1. */
    val nth: Int? = null,
    /** Jour du mois ; -1 pour la fin du mois. */
    val monthDay: Int? = null,
    /** Dernier jour possible, inclus. */
    val until: LocalDate? = null,
) {
    /** Complète « toutes les semaines » ou « tous les mois » avec le jour de [date]. */
    fun on(date: LocalDate): Repeat = when {
        unit == RepeatUnit.WEEK && days.isEmpty() -> copy(days = setOf(date.dayOfWeek))
        unit == RepeatUnit.MONTH && nth == null && monthDay == null -> copy(monthDay = date.dayOfMonth)
        else -> this
    }

    /** Une date changée à la main déplace la répétition, sauf si elle en suit déjà le rythme. */
    fun movedTo(date: LocalDate): Repeat = when {
        fits(date) -> this
        unit == RepeatUnit.WEEK && days.size <= 1 -> copy(days = setOf(date.dayOfWeek))
        unit == RepeatUnit.MONTH -> copy(days = emptySet(), nth = null, monthDay = date.dayOfMonth)
        else -> this
    }

    /** Première date à partir de [from]. */
    fun first(from: LocalDate): LocalDate = generateSequence(from) { it.plusDays(1) }.first(::fits)

    /** Date qui suit [last], sans rattraper celles manquées avant [today] ; null quand la répétition est finie. */
    fun next(last: LocalDate, today: LocalDate): LocalDate? =
        generateSequence(step(last), ::step).first { it >= today }.takeIf { until == null || it <= until }

    private fun fits(date: LocalDate): Boolean = when (unit) {
        RepeatUnit.WEEK -> days.isEmpty() || date.dayOfWeek in days
        RepeatUnit.MONTH -> inMonth(YearMonth.from(date))?.let { it == date } ?: true
        else -> true
    }

    private fun step(date: LocalDate): LocalDate = when (unit) {
        RepeatUnit.DAY -> date.plusDays(every.toLong())
        RepeatUnit.WEEK -> {
            val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            days.sorted().map { monday.plusDays(it.value - 1L) }.firstOrNull { it > date }
                ?: monday.plusWeeks(every.toLong()).plusDays((days.minOrNull() ?: date.dayOfWeek).value - 1L)
        }
        RepeatUnit.MONTH -> YearMonth.from(date).plusMonths(every.toLong()).let { inMonth(it) ?: it.atDay(minOf(date.dayOfMonth, it.lengthOfMonth())) }
        RepeatUnit.YEAR -> date.plusYears(every.toLong())
    }

    private fun inMonth(month: YearMonth): LocalDate? = when {
        nth != null && days.isNotEmpty() -> month.atDay(1).with(TemporalAdjusters.dayOfWeekInMonth(nth, days.first()))
        monthDay == null -> null
        monthDay < 0 || monthDay > month.lengthOfMonth() -> month.atEndOfMonth()
        else -> month.atDay(monthDay)
    }

    fun toRule(): String = listOfNotNull(
        "FREQ=${unit.frequency}",
        "INTERVAL=$every".takeIf { every > 1 },
        days.takeIf { it.isNotEmpty() }?.sorted()?.joinToString(",", "BYDAY=") { "${nth ?: ""}${it.name.take(2)}" },
        // Le 31, c'est la fin du mois : l'agenda sauterait sinon les mois plus courts.
        monthDay?.let { "BYMONTHDAY=${if (it == 31) -1 else it}" },
        until?.let { "UNTIL=${it.toString().replace("-", "")}T235959Z" },
    ).joinToString(";")

    fun label(): String {
        val names = days.sorted().map { it.getDisplayName(TextStyle.FULL, Locale.FRENCH) }
        val text = when (unit) {
            RepeatUnit.DAY -> if (every == 1) "Tous les jours" else "Tous les $every jours"
            RepeatUnit.WEEK -> when {
                every > 1 -> "Toutes les $every semaines" + if (names.isEmpty()) "" else ", le ${names.and()}"
                days == WORKDAYS -> "Du lundi au vendredi"
                names.isEmpty() -> "Toutes les semaines"
                else -> "Tous les ${names.map { it + "s" }.and()}"
            }
            RepeatUnit.MONTH -> {
                val day = when {
                    nth != null -> "le ${ORDINALS[nth]} ${names.first()}"
                    monthDay == null -> null
                    monthDay < 0 -> "le dernier jour"
                    else -> "le ${if (monthDay == 1) "1er" else "$monthDay"}"
                }
                (if (every == 1) "Tous les mois" else "Tous les $every mois") + (day?.let { ", $it" } ?: "")
            }
            RepeatUnit.YEAR -> if (every == 1) "Tous les ans" else "Tous les $every ans"
        }
        return if (until == null) text else "$text, jusqu'au ${dayLabel(until, until.minusYears(1))}"
    }

    companion object {
        val WORKDAYS: Set<DayOfWeek> = DayOfWeek.entries.take(5).toSet()
        private val ORDINALS = mapOf(1 to "premier", 2 to "deuxième", 3 to "troisième", 4 to "quatrième", -1 to "dernier")

        private fun List<String>.and() = if (size < 2) joinToString("") else dropLast(1).joinToString(", ") + " et " + last()

        /** Relit [toRule] ; null si la règle est illisible. */
        fun parse(rule: String?): Repeat? = runCatching {
            val parts = rule!!.split(';').associate { it.substringBefore('=') to it.substringAfter('=') }
            val days = parts["BYDAY"]?.split(',').orEmpty()
            Repeat(
                RepeatUnit.entries.first { it.frequency == parts["FREQ"] },
                parts["INTERVAL"]?.toInt() ?: 1,
                days.map { day -> DayOfWeek.entries.first { it.name.startsWith(day.takeLast(2)) } }.toSet(),
                days.firstOrNull()?.dropLast(2)?.toIntOrNull(),
                parts["BYMONTHDAY"]?.toInt(),
                parts["UNTIL"]?.let { LocalDate.parse("${it.take(4)}-${it.substring(4, 6)}-${it.substring(6, 8)}") },
            )
        }.getOrNull()
    }
}
