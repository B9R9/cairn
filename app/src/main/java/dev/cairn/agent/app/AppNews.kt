package dev.cairn.agent.app

import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.items.FeedEntry
import dev.cairn.agent.domains.items.ItemKind
import dev.cairn.agent.domains.items.capitalized
import dev.cairn.agent.domains.items.timeLabel
import dev.cairn.agent.domains.items.toDay
import dev.cairn.agent.domains.items.whenLabel
import dev.cairn.agent.domains.kitchen.KitchenState
import dev.cairn.agent.domains.kitchen.Moment
import java.time.LocalDate
import java.time.ZoneId

/** Une ligne par app sur l'écran Apps : la dernière note, le prochain rendez-vous, le repas du jour. Rien si l'app est vide. */
internal fun appNews(feed: List<FeedEntry>, kitchen: KitchenState, now: Long, today: LocalDate, zone: ZoneId): Map<MiniApp, String> =
    buildMap {
        feed.filter { it is FeedEntry.Own && it.item.kind == ItemKind.NOTE }.maxByOrNull { it.createdAt }
            ?.let { put(MiniApp.NOTES, "Dernière : ${it.title}") }
        feed.filter { (it is FeedEntry.Event || it is FeedEntry.Departure) && it.hasTime && it.at!! >= now }.minByOrNull { it.at!! }
            ?.let { next ->
                val at = next.at!!
                val time = if (at.toDay(zone) == today) timeLabel(at, zone) else whenLabel(at, true, today, zone).replaceFirstChar { it.lowercase() }
                put(MiniApp.AGENDA, "Ensuite : ${next.title}, $time")
            }
        val meals = kitchen.planned.filter { it.day == today }
        (meals.find { it.moment == Moment.DINNER } ?: meals.firstOrNull())?.let { meal ->
            val moment = when (meal.moment) {
                Moment.DINNER -> "Ce soir"
                Moment.LUNCH -> "Ce midi"
                Moment.BREAKFAST -> "Ce matin"
                Moment.DESSERT -> "Dessert"
            }
            put(MiniApp.KITCHEN, "$moment : ${meal.name.capitalized()}")
        }
    }
