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

/**
 * Parseur déterministe d'expressions temporelles françaises.
 * Pure fonction Kotlin, sans dépendance Android. Clock injectable pour les tests.
 * Retourne null si aucune information temporelle n'est détectée.
 */
class ParseFrenchEvent(private val clock: Clock = Clock.systemDefaultZone()) {

    fun parse(input: String): CalendarEventDraft? {
        val text = input.trim()
        if (text.isEmpty()) return null

        val lower = text.lowercase(Locale.FRENCH)
        val now = LocalDateTime.now(clock)
        val today = now.toLocalDate()

        var title = text
        var location: String? = null
        var durationMin = 60L
        var startDate: LocalDate? = null
        var startTime: LocalTime? = null
        var hasTemporalInfo = false

        // --- Plage horaire : "de 14h à 15h30" (prioritaire) ---
        val rangePattern = Regex("""de\s+(\d{1,2})(?:h|:)(\d{2})?\s+(?:à|a)\s+(\d{1,2})(?:h|:)(\d{2})?""", RegexOption.IGNORE_CASE)
        val rangeMatch = rangePattern.find(lower)
        if (rangeMatch != null) {
            val startH = rangeMatch.groupValues[1].toInt()
            val startM = rangeMatch.groupValues[2].ifEmpty { "0" }.toInt()
            val endH = rangeMatch.groupValues[3].toInt()
            val endM = rangeMatch.groupValues[4].ifEmpty { "0" }.toInt()
            startTime = LocalTime.of(startH, startM)
            val endTime = LocalTime.of(endH, endM)
            durationMin = java.time.Duration.between(startTime, endTime).toMinutes()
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
                if (match != null) {
                    startTime = when (idx) {
                        0 -> LocalTime.of(
                            match.groupValues[1].toInt(),
                            match.groupValues[2].ifEmpty { "0" }.toInt()
                        )
                        1 -> LocalTime.of(match.groupValues[1].toInt(), match.groupValues[2].toInt())
                        2 -> LocalTime.of(12, 0)
                        3 -> LocalTime.of(0, 0)
                        else -> null
                    }
                    hasTemporalInfo = true
                    title = title.replace(match.value, "", ignoreCase = true).trim()
                    break
                }
            }
        }

        // --- Durée : "pendant 45 min" ---
        val durationPattern = Regex("""pendant\s+(\d+)\s*(?:min|minute)""", RegexOption.IGNORE_CASE)
        val durationMatch = durationPattern.find(lower)
        if (durationMatch != null) {
            durationMin = durationMatch.groupValues[1].toLong()
            hasTemporalInfo = true
            title = title.replace(durationMatch.value, "", ignoreCase = true).trim()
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
