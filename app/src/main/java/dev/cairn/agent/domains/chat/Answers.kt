package dev.cairn.agent.domains.chat

import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.items.dayEntries
import dev.cairn.agent.domains.items.dayLabel
import dev.cairn.agent.domains.items.timeLabel
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.shoppingNote
import java.time.LocalDate
import java.time.ZoneId

private const val MAX_LINES = 8

/** Le programme d'un ou plusieurs jours, sans ce qui est fait ni les notes sans date. */
internal fun agendaText(
    feed: List<FeedEntry>, from: LocalDate, to: LocalDate, today: LocalDate, zone: ZoneId, calendarAllowed: Boolean,
): String {
    val days = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to }.mapNotNull { day ->
        val lines = dayEntries(feed, day, zone).filter { it.at != null && (it as? FeedEntry.Own)?.item?.done != true }.map { entry ->
            val time = if (entry.hasTime) timeLabel(entry.at!!, zone) + " " else ""
            "• $time${entry.title}" + if (entry is FeedEntry.Proposal) " (à valider)" else ""
        }
        if (lines.isEmpty()) null else dayLabel(day, today) + " :\n" + short(lines)
    }.toList()
    val text = if (days.isEmpty()) "Rien de prévu " + (if (from == to) dayLabel(from, today).lowercase() else "sur ces jours") + "."
    else days.joinToString("\n\n")
    return if (calendarAllowed) text else "$text\n\nJe ne vois pas l'agenda du téléphone : autorise-le dans l'app Agenda."
}

internal fun mealsText(kitchen: KitchenState, today: LocalDate): String {
    val lines = kitchen.planned.map { meal -> "• " + (meal.day?.let { dayLabel(it, today) + " : " } ?: "") + meal.name.capitalized() }
    return if (lines.isEmpty()) "Aucun repas prévu dans Coursy." else "Repas prévus :\n" + short(lines)
}

internal fun shoppingText(kitchen: KitchenState): String {
    val lines = shoppingNote(kitchen).lines().filter { it.isNotBlank() }.map { "• $it" }
    return if (lines.isEmpty()) "Rien à acheter pour l'instant." else "À acheter :\n" + short(lines)
}

/** Une longue liste se lit dans son app, pas dans une bulle. */
private fun short(lines: List<String>): String {
    if (lines.size <= MAX_LINES) return lines.joinToString("\n")
    val hidden = lines.size - MAX_LINES
    return (lines.take(MAX_LINES) + if (hidden == 1) "et 1 autre" else "et $hidden autres").joinToString("\n")
}
