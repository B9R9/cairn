package dev.cairn.agent.domains.agenda

import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Brouillon d'événement calendaire produit par le parseur déterministe. */
data class CalendarEventDraft(
    val title: String,
    val startIso: String,
    val durationMin: Long,
    val location: String? = null,
    val confidence: Confidence = Confidence.FULL,
    /** Règle RRULE d'un rendez-vous répété. */
    val repeat: String? = null,
)

enum class Confidence { FULL, PARTIAL }

private val DAYS_FR = mapOf(
    "lundi" to DayOfWeek.MONDAY,
    "mardi" to DayOfWeek.TUESDAY,
    "mercredi" to DayOfWeek.WEDNESDAY,
    "jeudi" to DayOfWeek.THURSDAY,
    "vendredi" to DayOfWeek.FRIDAY,
    "samedi" to DayOfWeek.SATURDAY,
    "dimanche" to DayOfWeek.SUNDAY,
)

private val MONTHS_FR = mapOf(
    "janvier" to 1, "février" to 2, "fevrier" to 2, "mars" to 3,
    "avril" to 4, "mai" to 5, "juin" to 6,
    "juillet" to 7, "août" to 8, "aout" to 8, "septembre" to 9,
    "octobre" to 10, "novembre" to 11, "décembre" to 12, "decembre" to 12,
)

private val DURATION = Regex(
    """pendant\s+(?:(\d{1,2})\s*h(?:eures?)?(?!\p{L})\s*(?:(\d{1,2})(?!\s*h|\d|:)\s*(?:min(?:utes?)?)?)?|(\d{1,3})\s*min(?:utes?)?)"""
)

/** null pour une heure impossible (« 25h »). */
private fun timeOf(hour: String, minute: String): LocalTime? {
    val h = hour.toInt()
    val m = minute.ifEmpty { "0" }.toInt()
    return if (h in 0..23 && m in 0..59) LocalTime.of(h, m) else null
}

/**
 * Parseur déterministe d'expressions temporelles françaises.
 * Pure fonction Kotlin, sans dépendance Android. Clock injectable pour les tests.
 * Retourne null si aucune information temporelle n'est détectée.
 */
class ParseFrenchEvent(private val clock: Clock = Clock.systemDefaultZone()) {

    fun parse(input: String): CalendarEventDraft? {
        val text = input.trim()
        if (text.isEmpty()) return null

        var lower = text.lowercase(Locale.FRENCH)
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()

        var title = text
        var location: String? = null
        var durationMin = 60L
        var startDate: LocalDate? = null
        var startTime: LocalTime? = null
        var hasTemporalInfo = false

        // --- Durée : "pendant 45 min", "pendant 2h", "pendant 1h30" ---
        // Retirée du texte avant de chercher l'heure : « pendant 2h » n'est pas 02:00.
        val durationMatch = DURATION.find(lower)
        if (durationMatch != null) {
            val (hours, minutesAfterHours, minutes) = durationMatch.destructured
            val total = (hours.toLongOrNull() ?: 0) * 60 +
                (minutesAfterHours.toLongOrNull() ?: 0) + (minutes.toLongOrNull() ?: 0)
            if (total > 0) durationMin = total
            hasTemporalInfo = true
            lower = lower.replace(durationMatch.value, " ")
            title = title.replace(durationMatch.value, " ", ignoreCase = true).trim()
        }

        // --- Plage horaire : "de 14h à 15h30" (prioritaire) ---
        val rangePattern = Regex("""de\s+(\d{1,2})(?:h|:)(\d{2})?\s+(?:à|a)\s+(\d{1,2})(?:h|:)(\d{2})?""", RegexOption.IGNORE_CASE)
        val rangeMatch = rangePattern.find(lower)
        val range = rangeMatch?.let {
            val (startH, startM, endH, endM) = it.destructured
            val from = timeOf(startH, startM)
            val to = timeOf(endH, endM)
            if (from != null && to != null) from to to else null
        }
        if (rangeMatch != null && range != null) {
            startTime = range.first
            durationMin = java.time.Duration.between(range.first, range.second).toMinutes()
            if (durationMin <= 0) durationMin = 60
            hasTemporalInfo = true
            title = title.replace(rangeMatch.value, "", ignoreCase = true).trim()
        } else {
            // --- Heure simple : "14h", "14h30", "14:30", "midi", "9:15" ---
            // On capture aussi le "à" optionnel qui précède l'heure
            val timePatterns = listOf(
                Regex("""(?:à\s+)?(\d{1,2})h(\d{2})?""", RegexOption.IGNORE_CASE),
                Regex("""(?:à\s+)?(\d{1,2}):(\d{2})""", RegexOption.IGNORE_CASE),
                Regex("""\bmidi\b""", RegexOption.IGNORE_CASE),
                Regex("""\bminuit\b""", RegexOption.IGNORE_CASE),
            )
            for ((idx, pattern) in timePatterns.withIndex()) {
                val match = pattern.find(lower)
                val time = when {
                    match == null -> null
                    idx <= 1 -> timeOf(match.groupValues[1], match.groupValues[2])
                    idx == 2 -> LocalTime.of(12, 0)
                    else -> LocalTime.MIDNIGHT
                }
                if (match != null && time != null) {
                    startTime = time
                    hasTemporalInfo = true
                    title = title.replace(match.value, "", ignoreCase = true).trim()
                    break
                }
            }
        }

        // --- Date relative : aujourd'hui, demain, après-demain ---
        when {
            Regex("""aujourd['’]hui\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> {
                startDate = today
                hasTemporalInfo = true
                title = title.replace(Regex("""aujourd['’]hui\b""", RegexOption.IGNORE_CASE), "").trim()
            }
            Regex("""après[- ]demain\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> {
                startDate = today.plusDays(2)
                hasTemporalInfo = true
                title = title.replace(Regex("""après[- ]demain\b""", RegexOption.IGNORE_CASE), "").trim()
            }
            Regex("""\bdemain\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower) -> {
                startDate = today.plusDays(1)
                hasTemporalInfo = true
                title = title.replace(Regex("""\bdemain\b""", RegexOption.IGNORE_CASE), "").trim()
            }
        }

        // --- Jour de la semaine nommé : lundi..dimanche ---
        if (startDate == null) {
            for ((dayName, dayOfWeek) in DAYS_FR) {
                if (Regex("""\b$dayName\b""", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
                    val currentDow = today.dayOfWeek
                    val daysUntil = (dayOfWeek.value - currentDow.value + 7) % 7
                    startDate = if (daysUntil == 0) today.plusWeeks(1) else today.plusDays(daysUntil.toLong())
                    hasTemporalInfo = true
                    title = title.replace(Regex("""\b$dayName\b""", RegexOption.IGNORE_CASE), "").trim()
                    break
                }
            }
        }

        // --- Date explicite : "18/12", "18 décembre" ---
        if (startDate == null) {
            val slashDatePattern = Regex("""(\d{1,2})/(\d{1,2})""")
            val slashMatch = slashDatePattern.find(lower)
            if (slashMatch != null) {
                val day = slashMatch.groupValues[1].toInt()
                val month = slashMatch.groupValues[2].toInt()
                val year = if (month < today.monthValue) today.year + 1 else today.year
                startDate = try { LocalDate.of(year, month, day) } catch (e: Exception) { null }
                if (startDate != null) {
                    hasTemporalInfo = true
                    title = title.replace(slashMatch.value, "").trim()
                }
            } else {
                val monthNamePattern = Regex("""(\d{1,2})\s+(janvier|février|fevrier|mars|avril|mai|juin|juillet|août|aout|septembre|octobre|novembre|décembre|decembre)""", RegexOption.IGNORE_CASE)
                val monthMatch = monthNamePattern.find(lower)
                if (monthMatch != null) {
                    val day = monthMatch.groupValues[1].toInt()
                    val month = MONTHS_FR[monthMatch.groupValues[2].lowercase()] ?: 0
                    if (month > 0) {
                        val year = if (month < today.monthValue) today.year + 1 else today.year
                        startDate = try { LocalDate.of(year, month, day) } catch (e: Exception) { null }
                        if (startDate != null) {
                            hasTemporalInfo = true
                            title = title.replace(monthMatch.value, "", ignoreCase = true).trim()
                        }
                    }
                }
            }
        }

        // --- Lieu : "chez X" en fin de chaîne (après extraction temps) ---
        val chezPattern = Regex("""\s+chez\s+([^,.]+)$""", RegexOption.IGNORE_CASE)
        val chezMatch = chezPattern.find(title)
        if (chezMatch != null) {
            location = chezMatch.groupValues[1].trim()
            title = title.replace(chezMatch.value, "").trim()
        }

        // Si aucune info temporelle détectée, retourner null
        if (!hasTemporalInfo) return null
        if (startDate == null) startDate = today

        // Nettoyage du titre : supprimer les mots-outils orphelins en fin de chaîne
        title = title
            .replace(Regex("""\s+"""), " ")
            .replace(" ,", ",")
            .replace(Regex("""^(?:à|a|de|chez|le|la|les|du|des|au|aux)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+(?:à|a|de|chez|le|la|les|du|des|au|aux)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[,;:\s]+|[,;:\s]+$"""), "")
            .trim()

        if (title.isEmpty()) return null

        val confidence = if (startTime == null) Confidence.PARTIAL else Confidence.FULL
        val startDateTime = LocalDateTime.of(startDate, startTime ?: LocalTime.of(9, 0))
        val startIso = startDateTime.atZone(clock.zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        return CalendarEventDraft(
            title = title,
            startIso = startIso,
            durationMin = durationMin,
            location = location,
            confidence = confidence,
        )
    }
}
