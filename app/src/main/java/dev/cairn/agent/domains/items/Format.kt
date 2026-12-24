package dev.cairn.agent.domains.items

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)
private val DAY_YEAR = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.FRENCH)
private val LONG_DAY = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.FRENCH)

internal fun String.capitalized() = replaceFirstChar { it.titlecase(Locale.FRENCH) }

internal fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Aujourd'hui"
    today.plusDays(1) -> "Demain"
    today.minusDays(1) -> "Hier"
    else -> (if (day.year == today.year) DAY else DAY_YEAR).format(day).capitalized()
}

internal fun longDayLabel(day: LocalDate): String = LONG_DAY.format(day).capitalized()

internal fun timeLabel(millis: Long, zone: ZoneId): String = TIME.format(Instant.ofEpochMilli(millis).atZone(zone))

internal fun whenLabel(millis: Long, hasTime: Boolean, today: LocalDate, zone: ZoneId): String {
    val day = dayLabel(millis.toDay(zone), today)
    return if (hasTime) "$day, ${timeLabel(millis, zone)}" else day
}

internal fun durationLabel(minutes: Long): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0L -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
}
