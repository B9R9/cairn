package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.items.Repeat
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Quand, tel que dit dans une phrase, et ce qu'il en reste une fois retiré. */
internal data class Timing(
    val rest: String,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    /** « matin », « midi », « après-midi » ou « soir », si la phrase le dit sans heure précise. */
    val part: String? = null,
    val durationMin: Long? = null,
    /** Faux si le jour est seulement déduit de l'heure. */
    val daySaid: Boolean = date != null,
    /** [date] en est alors la première fois. */
    val repeat: Repeat? = null,
) {
    val isEmpty get() = date == null && time == null
}

private val I = RegexOption.IGNORE_CASE

private val NUMBERS = mapOf(
    "vingt[- ]quatre" to 24, "vingt[- ]trois" to 23, "vingt[- ]deux" to 22, "vingt[- ]et[- ]une?" to 21, "vingt[- ]cinq" to 25,
    "dix[- ]neuf" to 19, "dix[- ]huit" to 18, "dix[- ]sept" to 17, "quarante[- ]cinq" to 45, "quarante" to 40, "cinquante" to 50,
    "trente" to 30, "vingt" to 20, "seize" to 16, "quinze" to 15, "quatorze" to 14, "treize" to 13, "douze" to 12, "onze" to 11,
    "dix" to 10, "neuf" to 9, "huit" to 8, "sept" to 7, "six" to 6, "cinq" to 5, "quatre" to 4, "trois" to 3, "deux" to 2, "une?" to 1,
)
internal val NUMBER = NUMBERS.keys.joinToString("|")
internal fun number(text: String): Int? =
    text.toIntOrNull() ?: NUMBERS.entries.firstOrNull { Regex(it.key, I).matches(text) }?.value

internal const val END = "(?![\\p{L}\\d])"
internal const val START = "(?<![\\p{L}\\d'-])"

private val DELAY = Regex("$START(?:dans|d'ici) (\\d{1,3}|$NUMBER) ?(minutes?|mins?|heures?|h|jours?|semaines?|mois)( et demie?)?$END", I)
private val HALF_HOUR = Regex("$START(?:dans|d'ici) (?:une )?demi[- ]heure$END", I)
private val QUARTER = Regex("$START(?:dans|d'ici) (un|trois) quarts? d'heure$END", I)

/** « pendant 45 minutes », « dure 2h » : une durée, pas une heure. */
private val DURATION = Regex("$START(pendant|durant|dure|durée|depuis|en|toutes les|il y a) (\\d{1,3}|$NUMBER) ?(heures?|h|minutes?|min)(?: ?(\\d{2})|( et demie))?$END", I)

private val LENGTH = Regex("$START\\d{1,2} ?(?:h|heures?)(?: ?\\d{2})? (?:de (?:route|trajet|marche|train|avion|voiture|vol|travail|sommeil|retard|cours|musique)|par (?:jour|semaine))$END", I)

private const val CLOCK_LEAD = "(?:(?:aux alentours de|à partir de|au plus tard à|jusqu'à|autour de|avant|vers|dès|pour|de|à|a) )?"
private const val CLOCK = "(\\d{1,2}) ?(?:h|heures?) ?(\\d{2})?|(\\d{1,2}):(\\d{2})"
private val RANGE = Regex("$START(?:de |entre )?(?:$CLOCK)$END ?(?:à|a|et|-|jusqu'à) ?(?:$CLOCK)$END", I)
private val TIME = Regex(
    "$START$CLOCK_LEAD(?:$CLOCK|(?<!ce )(midi|minuit))$END" +
        "( et demie?| et quart| trois[- ]quarts| moins le quart| moins (?:\\d{1,2}|$NUMBER)| (?:quarante[- ]cinq|quarante|cinquante|vingt[- ]cinq|trente|quinze)$END| (?:$NUMBER)(?! \\p{L}))?" +
        "(?: (?:pile|précises?|environ))?( du matin| du soir| de l'après-midi| de l'aprem)?$END", I,
)
private val SPOKEN_HOUR = Regex("$START((?:à|vers|avant|dès|pour|de|jusqu'à) )?($NUMBER) heures?$END", I)
/** « lundi à 10 » : l'heure n'est sûre qu'avec un jour. */
private val BARE_HOUR = Regex("$START(?:à|vers) (\\d{1,2})$", I)

private const val DAYS = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
private const val MONTHS = "janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre"
private const val PARTS = "matin|matinée|midi|après-midi|après midi|aprem|soir|soirée|nuit"
private const val LEAD =
    "(?:(?:au plus tard|avant|d'ici|pour|dès|à partir de|à partir du|jusqu'à|jusqu'au|vers|de|du|à|au) )?(?:(?:le|ce|cet|cette|la|l') ?)?"
private const val PART_AFTER = "(?: (?:au |le |dans la |dans l'|en fin d'|en |à |de la |de l'|cette )?($PARTS))?"

private val FULL_DATE = Regex("$START$LEAD(?:(?:$DAYS) )?(?:le )?(\\d{1,2}|1er|premier) ($MONTHS)(?: (\\d{4}))?$PART_AFTER$END", I)
private val SLASH_DATE = Regex("$START$LEAD(?:(?:$DAYS) )?(?:le )?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?$PART_AFTER$END", I)
private val AFTER_TOMORROW = Regex("$START$LEAD(?:après|apres)[- ]demain$PART_AFTER$END", I)
private val TOMORROW = Regex("$START${LEAD}demain$PART_AFTER$END", I)
private val TODAY = Regex("$START${LEAD}aujourd'hui$PART_AFTER$END", I)
private val THIS_PART = Regex("$START(?:pour |dès |avant )?(?:ce|cet|cette) ($PARTS)$END", I)
private val SOON = Regex("$START(?:tout à l'heure|tout de suite|maintenant|dans la journée)$END", I)
private val WEEKEND = Regex("$START(?:pour |avant |dans )?(?:le |ce |du |au )?(?:week[- ]?end)( prochain)?$END", I)
private val NEXT_WEEK = Regex("$START(?:pour |dans |de |dès )?la semaine prochaine$END", I)
private val NEXT_MONTH = Regex("$START(?:pour |dans |dès )?le mois prochain$END", I)
private val END_OF_MONTH = Regex("$START(?:avant |pour |d'ici )?(?:à )?(?:la )?fin (?:du|de ce) mois$END", I)
private val IN_MONTH = Regex("$START(?:avant |pour |d'ici )?(?:à )?(?:la )?(en|fin|début|mi)[- ](?:de )?($MONTHS)(?: (20\\d{2}))?$END", I)
private val BEFORE_MONTH = Regex("$START(?:avant|d'ici|courant) ($MONTHS)$END", I)
private val WHOLE_MONTH = Regex("(?<!\\d )$START(?:de |en |du mois de )?($MONTHS)$END", I)
/** Fin d'une répétition : « jusqu'au 30 juin », « jusqu'à fin juin ». */
private val UNTIL = Regex("${START}jusqu'(?:au|à|en) (?:la )?(?:fin (?:de )?)?(?:(\\d{1,2}|1er) )?($MONTHS)(?: (\\d{4}))?$END", I)
private val WEEKDAY = Regex("$START$LEAD($DAYS)( prochain| qui vient| en huit)?$PART_AFTER$END", I)
/** « le 15 », suivi de rien qui en ferait un numéro. */
private val DAY_NUMBER = Regex("$START(?:avant |pour |d'ici |dès |jusqu'au )?le (\\d{1,2}|1er)$END(?=\\s*(?:$|,|à |vers |au |et |il |je |on |pour ))", I)
private val EARLY = Regex(",? (?:à la première heure|en fin de journée|en début de journée|dans la journée)$END", I)

private val DANGLING = Regex("(?:\\s+(?:avant|pour|d'ici|vers|dès|à|de|du|le|la|au|et|au plus tard)|[\\s,;:-])+$", I)
private val LEADING = Regex("^[\\s,;:.-]+")

/** Lit la date et l'heure d'une phrase française, écrite ou dictée. [now] sert de repère. */
internal fun readTiming(input: String, now: LocalDateTime): Timing {
    val today = now.toLocalDate()
    var text = input
    var date: LocalDate? = null
    var time: LocalTime? = null
    var part: String? = null
    var duration: Long? = null

    /** Retire [match] de la phrase. */
    fun cut(match: MatchResult) { text = text.replaceRange(match.range, " ") }
    fun part(name: String?) {
        val value = name?.lowercase() ?: return
        part = when {
            value.startsWith("matin") -> "matin"
            value == "midi" -> "midi"
            value.startsWith("ap") -> "après-midi"
            else -> "soir"
        }
    }

    // Les durées sont mises à l'abri : « pendant 2h » n'est pas deux heures du matin.
    val kept = mutableListOf<String>()
    text = DURATION.replace(text) { match ->
        val (lead, amount, unit, minutes, half) = match.destructured
        if (lead.lowercase() in setOf("pendant", "durant")) {
            val count = number(amount) ?: 0
            duration = if (unit.startsWith("h", true)) count * 60L + (minutes.toLongOrNull() ?: 0) + (if (half.isEmpty()) 0 else 30) else count.toLong()
        }
        kept += match.value
        MASK + (kept.size - 1) + MASK
    }

    text = LENGTH.replace(text) { kept += it.value; MASK + (kept.size - 1) + MASK }

    // Avant le reste : « tous les lundis » n'est pas lundi prochain.
    val every = readRepeat(text)
    var repeat = every?.repeat
    if (every != null) {
        text = text.replaceRange(every.range, " ")
        part(every.part)
        UNTIL.find(text)?.let { match ->
            val (day, name, year) = match.destructured
            val month = month(name)
            val end = YearMonth.of(year.toIntOrNull() ?: if (month < today.monthValue) today.year + 1 else today.year, month)
            repeat = repeat?.copy(until = if (day.isEmpty()) end.atEndOfMonth() else end.atDay((day.toIntOrNull() ?: 1).coerceIn(1, end.lengthOfMonth())))
            cut(match)
        }
    }

    val delay = DELAY.find(text)
    val halfHour = HALF_HOUR.find(text)
    val quarter = QUARTER.find(text)
    var after: LocalDateTime? = null
    if (halfHour != null) { after = now.plusMinutes(30); cut(halfHour) }
    else if (quarter != null) { after = now.plusMinutes(if (quarter.groupValues[1].equals("un", true)) 15 else 45); cut(quarter) }
    else if (delay != null) {
        val (amount, unit, half) = delay.destructured
        val count = (number(amount) ?: 1).toLong()
        val name = unit.lowercase()
        when {
            name.startsWith("min") -> after = now.plusMinutes(count)
            name.startsWith("h") -> after = now.plusHours(count).plusMinutes(if (half.isEmpty()) 0 else 30)
            name.startsWith("j") -> date = today.plusDays(count)
            name.startsWith("s") -> date = today.plusWeeks(count)
            else -> date = today.plusMonths(count)
        }
        cut(delay)
    }
    after?.let { date = it.toLocalDate(); time = it.toLocalTime().withSecond(0).withNano(0) }

    if (time == null) {
        text = SPOKEN_HOUR.replace(text) { match ->
            val (lead, amount) = match.destructured
            // « une heure » sans « à » est une durée.
            if (lead.isEmpty() && number(amount) == 1) match.value else "$lead${number(amount)}h"
        }
        val range = RANGE.find(text)
        val from = range?.let { clock(it.groupValues, 1) }
        val to = range?.let { clock(it.groupValues, 5) }
        if (from != null && to != null && to > from) {
            time = from
            duration = java.time.Duration.between(from, to).toMinutes()
            cut(range)
        } else TIME.findAll(text).firstOrNull { said(it) != null }?.let { match ->
            time = said(match)
            cut(match)
        }
    }

    if (date == null) {
        fun find(regex: Regex, read: (MatchResult) -> LocalDate?): Boolean {
            val match = regex.find(text) ?: return false
            date = read(match) ?: return false
            cut(match)
            return true
        }
        fun of(day: String, month: Int, year: String): LocalDate? {
            val number = if (day.lowercase() in setOf("1er", "premier")) 1 else day.toInt()
            return try {
                if (year.isNotEmpty()) LocalDate.of(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month, number)
                else LocalDate.of(today.year, month, number).let { if (it < today) it.plusYears(1) else it }
            } catch (e: DateTimeException) {
                null
            }
        }
        find(FULL_DATE) { m -> of(m.groupValues[1], month(m.groupValues[2]), m.groupValues[3]).also { part(m.groupValues[4].ifEmpty { null }) } } ||
            find(SLASH_DATE) { m -> of(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3]).also { part(m.groupValues[4].ifEmpty { null }) } } ||
            find(AFTER_TOMORROW) { m -> part(m.groupValues[1].ifEmpty { null }); today.plusDays(2) } ||
            find(TOMORROW) { m -> part(m.groupValues[1].ifEmpty { null }); today.plusDays(1) } ||
            find(TODAY) { m -> part(m.groupValues[1].ifEmpty { null }); today } ||
            find(THIS_PART) { m -> part(m.groupValues[1]); today } ||
            find(NEXT_WEEK) { today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) } ||
            find(NEXT_MONTH) { today.plusMonths(1).withDayOfMonth(1) } ||
            find(END_OF_MONTH) { YearMonth.from(today).atEndOfMonth() } ||
            find(IN_MONTH) { m ->
                val target = month(m.groupValues[2])
                val month = YearMonth.of(m.groupValues[3].toIntOrNull() ?: if (target < today.monthValue) today.year + 1 else today.year, target)
                when (m.groupValues[1].lowercase()) {
                    "fin" -> month.atEndOfMonth()
                    "mi" -> month.atDay(15)
                    else -> month.atDay(1).coerceAtLeast(today)
                }
            } ||
            find(BEFORE_MONTH) { m ->
                val target = month(m.groupValues[1])
                LocalDate.of(if (target <= today.monthValue) today.year + 1 else today.year, target, 1)
            } ||
            find(WEEKEND) { m ->
                today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).let { if (m.groupValues[1].isEmpty() || it > today) it else it.plusWeeks(1) }
            } ||
            find(WEEKDAY) { m ->
                part(m.groupValues[3].ifEmpty { null })
                val next = today.with(TemporalAdjusters.next(DayOfWeek.of(DAYS.split('|').indexOf(m.groupValues[1].lowercase()) + 1)))
                if ("huit" in m.groupValues[2]) next.plusWeeks(1) else next
            } ||
            find(DAY_NUMBER) { m ->
                val day = m.groupValues[1].removeSuffix("er").toInt()
                generateSequence(YearMonth.from(today)) { it.plusMonths(1) }.take(3)
                    .firstOrNull { it.isValidDay(day) && it.atDay(day) >= today }?.atDay(day)
            } ||
            find(SOON) { today }
    }
    EARLY.find(text)?.let(::cut)
    if (time == null && (date != null || Vocabulary.APPOINTMENT.containsMatchIn(text.trim()))) {
        val bare = BARE_HOUR.find(text.trimEnd())
        if (bare != null && bare.groupValues[1].toInt() in 0..23) {
            time = LocalTime.of(bare.groupValues[1].toInt(), 0)
            text = text.trimEnd().removeRange(bare.range)
        }
    }

    val daySaid = date != null || repeat != null
    if (time == null && part == "midi") time = LocalTime.NOON
    val said = time
    if (said != null && after == null) {
        if ((part == "soir" && said.hour in 5..11) || (part == "après-midi" && said.hour in 1..7)) time = said.plusHours(12)
        // « à 8h » dit le soir vise le lendemain.
        if (date == null && repeat == null) date = if (today.atTime(time) > now) today else today.plusDays(1)
    }
    repeat = repeat?.let {
        val from = date ?: if (time?.let { hour -> today.atTime(hour) <= now } == true) today.plusDays(1) else today
        it.on(from).also { rule -> date = rule.first(from) }
    }
    text = text.replace(Regex("$MASK(\\d+)$MASK")) { kept[it.groupValues[1].toInt()] }
    return Timing(
        text.replace(Regex("\\s+"), " ").replace(" ,", ",").replace(LEADING, "").replace(DANGLING, "").trim(),
        date, time, part, duration, daySaid, repeat,
    )
}

/** « mes rendez-vous de janvier » : tout le mois, à partir d'aujourd'hui. */
internal fun wholeMonth(text: String, today: LocalDate): Pair<LocalDate, LocalDate>? {
    val target = month((WHOLE_MONTH.find(text) ?: return null).groupValues[1])
    val month = YearMonth.of(if (target < today.monthValue) today.year + 1 else today.year, target)
    return maxOf(month.atDay(1), today) to month.atEndOfMonth()
}

private const val MASK = "\u0001"

private fun month(name: String) = MONTHS.split('|').filter { it != "fevrier" && it != "aout" && it != "decembre" }
    .indexOf(name.lowercase().replace("fevrier", "février").replace("aout", "août").replace("decembre", "décembre")) + 1

private fun clock(groups: List<String>, at: Int): LocalTime? {
    val hour = groups[at].ifEmpty { groups[at + 2] }.toIntOrNull() ?: return null
    val minute = groups[at + 1].ifEmpty { groups[at + 3] }.toIntOrNull() ?: 0
    return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
}

/** Null pour une heure impossible, comme « 48h ». */
private fun said(match: MatchResult): LocalTime? {
    val groups = match.groupValues
    var time = when (groups[5].lowercase()) {
        "midi" -> LocalTime.NOON
        "minuit" -> LocalTime.MIDNIGHT
        else -> clock(groups, 1) ?: return null
    }
    val more = groups[6].trim().lowercase()
    time = when {
        more.isEmpty() -> time
        more.startsWith("et demi") -> time.plusMinutes(30)
        more == "et quart" -> time.plusMinutes(15)
        more == "moins le quart" -> time.minusMinutes(15)
        more.startsWith("moins ") -> time.minusMinutes((number(more.removePrefix("moins ")) ?: 0).toLong())
        more.startsWith("trois") && "quart" in more -> time.plusMinutes(45)
        else -> time.plusMinutes((number(more) ?: 0).toLong())
    }
    val half = groups[7].lowercase()
    return if (time.hour < 12 && ("soir" in half || "apr" in half)) time.plusHours(12) else time
}
