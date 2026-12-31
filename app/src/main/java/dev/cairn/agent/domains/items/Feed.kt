package dev.cairn.agent.domains.items

import dev.cairn.agent.domains.agenda.CalendarEvent
import dev.cairn.agent.domains.agenda.CalendarEventDraft
import dev.cairn.agent.domains.departure.DeparturePlanEntity
import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.sharing.Involved
import dev.cairn.agent.domains.sharing.ItemPersonEntity
import dev.cairn.agent.domains.sharing.ME
import dev.cairn.agent.domains.sharing.PersonEntity
import dev.cairn.agent.domains.sharing.PersonRole
import dev.cairn.agent.domains.sharing.Response
import dev.cairn.agent.shared.db.PendingActionEntity
import dev.cairn.agent.shared.db.PendingActionType
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import org.json.JSONObject

/** Tout ce que les écrans affichent, quelle que soit la table d'origine. */
sealed interface FeedEntry {
    /** Stable et unique : sert de clé de liste et d'adresse de navigation. */
    val key: String
    val title: String

    /** Date utile : échéance, début ou heure de départ. */
    val at: Long?
    val hasTime: Boolean
    val importance: Importance get() = Importance.NORMAL
    val createdAt: Long

    data class Own(
        val item: ItemEntity,
        val openActions: Int = 0,
        val people: List<Involved> = emptyList(),
        /** Nom de la personne qui a envoyé l'item. */
        val author: String? = null,
    ) : FeedEntry {
        private val mine get() = people.find { it.personId == ME && it.role == PersonRole.NEEDED && !item.done }
        val awaitsMe get() = mine?.response == Response.PENDING
        val declinedByMe get() = mine?.response == Response.DECLINED
        val declinedByOther get() = item.shared && !item.done &&
            people.any { it.personId != ME && it.role == PersonRole.NEEDED && it.response == Response.DECLINED }

        /** « De Léa », « Paul n'a pas répondu »… */
        val sharingLabels: List<String>
            get() = listOfNotNull(author?.let { "De $it" }) + people.map { it.label(item.shared) } +
                listOfNotNull("Partagé".takeIf { item.shared && author == null && people.isEmpty() })


        override val key get() = "item:${item.id}"
        override val title get() = item.displayTitle
        override val at get() = item.dueAt
        override val hasTime get() = item.dueHasTime
        override val importance get() = item.importance
        override val createdAt get() = item.createdAt
    }

    /** Rendez-vous préparé par Cairn, pas encore dans l'agenda. */
    data class Proposal(val actionId: Long, val draft: CalendarEventDraft, override val createdAt: Long) : FeedEntry {
        override val key get() = "proposal:$actionId"
        override val title get() = draft.title
        override val at: Long = OffsetDateTime.parse(draft.startIso).toInstant().toEpochMilli()
        override val hasTime get() = true
    }

    data class Departure(val plan: DeparturePlanEntity) : FeedEntry {
        override val key get() = "departure:${plan.id}"
        override val title get() = plan.label
        override val at get() = plan.departureTimeMillis
        override val hasTime get() = true
        override val createdAt get() = plan.departureTimeMillis
    }

    data class Event(val event: CalendarEvent) : FeedEntry {
        override val key get() = "event:${event.eventId}:${event.startMillis}"
        override val title get() = event.title
        override val at get() = event.startMillis
        override val hasTime get() = !event.allDay
        override val createdAt get() = event.startMillis
    }

    /** Une échéance d'une app du catalogue : le contrôle technique, un anniversaire. [close] : à montrer dès maintenant. */
    data class Reminder(val card: Card, override val at: Long, val close: Boolean) : FeedEntry {
        override val key get() = "card:${card.id}"
        override val title get() = card.title
        override val hasTime get() = false
        override val createdAt get() = card.createdAt
    }
}

internal fun buildFeed(
    items: List<ItemEntity>,
    pending: List<PendingActionEntity>,
    departures: List<DeparturePlanEntity>,
    events: List<CalendarEvent>,
    people: List<PersonEntity> = emptyList(),
    links: List<ItemPersonEntity> = emptyList(),
    reminders: List<FeedEntry> = emptyList(),
): List<FeedEntry> {
    val openByParent = items.filter { it.kind == ItemKind.ACTION && !it.done }.groupingBy { it.parentId }.eachCount()
    val names = people.associate { it.id to it.name } + (ME to "toi")
    val involved = links.groupBy({ it.itemId }) { link ->
        names[link.personId]?.let { Involved(link.personId, it, link.role, link.response) }
    }
    return items.map { item ->
        FeedEntry.Own(
            item, openByParent[item.id] ?: 0, involved[item.id].orEmpty().filterNotNull().sortedBy { it.name },
            names[item.authorId],
        )
    } +
        pending.mapNotNull(::proposal) +
        departures.map { FeedEntry.Departure(it) } +
        events.map { FeedEntry.Event(it) } + reminders
}

/** Null si l'action n'est pas un rendez-vous lisible : une ligne abîmée ne doit pas bloquer l'écran. */
private fun proposal(action: PendingActionEntity): FeedEntry.Proposal? {
    if (action.type != PendingActionType.CALENDAR_EVENT) return null
    return runCatching { FeedEntry.Proposal(action.id, draftFromJson(action.payloadJson), action.createdAt) }.getOrNull()
}

internal fun draftFromJson(json: String): CalendarEventDraft {
    val payload = JSONObject(json)
    return CalendarEventDraft(
        title = payload.getString("title"),
        startIso = payload.getString("startIso"),
        durationMin = payload.getLong("durationMin"),
        location = payload.optString("location").takeIf { it.isNotBlank() },
        repeat = payload.optString("repeat").takeIf { it.isNotBlank() },
    )
}

internal fun CalendarEventDraft.toJson(): String = JSONObject()
    .put("title", title).put("startIso", startIso).put("durationMin", durationMin)
    .apply { location?.let { put("location", it) }; repeat?.let { put("repeat", it) } }
    .toString()

/** [waiting] : ce qui est replié tant qu'on ne le demande pas. */
data class Section(val title: String, val entries: List<FeedEntry>, val waiting: List<FeedEntry> = emptyList())

/** Replie ce qui peut attendre. */
internal fun Section.calmed(day: LocalDate, zone: ZoneId): Section {
    val shown = calm(entries, day, zone)
    return copy(entries = shown, waiting = entries - shown.toSet())
}

internal fun Long.toDay(zone: ZoneId): LocalDate = Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

private val FeedEntry.isDone get() = this is FeedEntry.Own && item.done
private val FeedEntry.isNote get() = this is FeedEntry.Own && item.kind == ItemKind.NOTE

private fun FeedEntry.isOn(day: LocalDate, zone: ZoneId): Boolean = when (this) {
    is FeedEntry.Event -> day in event.firstDay..event.lastDay
    else -> at?.toDay(zone) == day
}

/** Le plus proche d'abord ; sans date, à la fin et du plus récent au plus ancien. */
private val byDate = compareBy<FeedEntry, Long?>(nullsLast()) { it.at }.thenByDescending { it.createdAt }
private val byImportance = compareByDescending<FeedEntry> { it.importance }.then(byDate)

/** Fini à l'instant [now]. Sans heure, ou toute la journée, ce n'est jamais fini avant demain. */
private fun FeedEntry.isOver(now: Long) = hasTime && (if (this is FeedEntry.Event) event.endMillis else at!!) <= now

private fun FeedEntry.isAhead(now: Long) = hasTime && at!! > now

/**
 * Récap de la journée à l'instant [now] : ce qui demande une action d'abord, ce qui est passé vers la fin.
 * Chaque entrée n'apparaît qu'une fois. Une tâche dont l'heure est passée reste à faire.
 */
internal fun todaySections(feed: List<FeedEntry>, today: LocalDate, zone: ZoneId, now: Long): List<Section> {
    val rest = feed.toMutableList()
    fun take(filter: (FeedEntry) -> Boolean): List<FeedEntry> = rest.filter(filter).also { rest.removeAll(it) }

    val done = take { it.isDone }.filter { (it as FeedEntry.Own).item.updatedAt.toDay(zone) == today }
    val awaitsMe = take { it is FeedEntry.Own && it.awaitsMe }
    val declined = take { it is FeedEntry.Own && it.declinedByOther }
    take { it is FeedEntry.Own && it.declinedByMe }
    val toValidate = take { it is FeedEntry.Proposal }
    val toDo = take { entry ->
        entry is FeedEntry.Own && entry.item.kind == ItemKind.ACTION &&
            (entry.at?.toDay(zone)?.let { it <= today } ?: (entry.importance == Importance.HIGH))
    }
    val over = take { it.isOn(today, zone) && it.isOver(now) }
    val ahead = take { it.isOn(today, zone) && it.isAhead(now) }
    val reminders = take { it is FeedEntry.Reminder }.filter { (it as FeedEntry.Reminder).close }
    val current = take { it.isOn(today, zone) }
    val added = take { it is FeedEntry.Own && it.createdAt.toDay(zone) == today }
    return listOf(
        Section("On t'attend", awaitsMe.sortedWith(byDate)),
        Section("À revoir", declined.sortedWith(byDate)),
        Section("À valider", toValidate.sortedWith(byDate)),
        Section(TO_DO, toDo.sortedWith(byImportance)),
        Section("En ce moment", current.sortedWith(byDate)),
        Section(AHEAD, ahead.sortedWith(byDate)),
        Section("À ne pas oublier", reminders.sortedWith(byDate)),
        Section("Ajouté aujourd'hui", added.sortedByDescending { it.createdAt }),
        Section(OVER, over.sortedWith(byDate)),
        Section("Fait aujourd'hui", done.sortedByDescending { (it as FeedEntry.Own).item.updatedAt }),
    ).filter { it.entries.isNotEmpty() }
}

/** Ce qui vient ensuite aujourd'hui, à une heure précise. */
internal fun nextOf(sections: List<Section>): FeedEntry? = sections.find { it.title == AHEAD }?.entries?.first()

/** Sans [entry], déjà montrée ailleurs sur l'écran. */
internal fun List<Section>.without(entry: FeedEntry?): List<Section> =
    map { it.copy(entries = it.entries - setOfNotNull(entry)) }.filter { it.entries.isNotEmpty() || it.waiting.isNotEmpty() }

enum class FeedFilter(val label: String) { ALL("Tous"), ACTIONS("Actions"), NOTES("Notes"), DATED("Rendez-vous"), SHARED("Partagés") }

enum class FeedSort(val label: String) { DATE("Date"), IMPORTANCE("Importance") }

/** Notes, actions, rendez-vous à valider et départs. L'agenda du téléphone n'est montré que par jour. */
internal fun allSections(
    feed: List<FeedEntry>, filter: FeedFilter, sort: FeedSort, today: LocalDate, zone: ZoneId,
): List<Section> {
    val shown = feed.filter { entry ->
        when (entry) {
            is FeedEntry.Event, is FeedEntry.Reminder -> false
            is FeedEntry.Departure -> entry.at.toDay(zone) >= today && filter in setOf(FeedFilter.ALL, FeedFilter.DATED)
            is FeedEntry.Proposal -> filter in setOf(FeedFilter.ALL, FeedFilter.DATED)
            is FeedEntry.Own -> when (filter) {
                FeedFilter.ALL -> true
                FeedFilter.ACTIONS -> entry.item.kind == ItemKind.ACTION
                FeedFilter.NOTES -> entry.item.kind == ItemKind.NOTE
                FeedFilter.DATED -> false
                FeedFilter.SHARED -> entry.item.shared
            }
        }
    }
    val (done, open) = shown.partition { it.isDone }
    val sections = when (sort) {
        FeedSort.IMPORTANCE -> Importance.entries.reversed().map { level ->
            Section(level.label, open.filter { it.importance == level }.sortedWith(byDate))
        }
        FeedSort.DATE -> {
            fun dated(match: (LocalDate) -> Boolean) =
                open.filter { entry -> entry.at?.toDay(zone)?.let(match) == true }.sortedWith(byDate)
            listOf(
                // Une note dont la date est passée n'est pas en retard : rien n'était à faire.
                Section("En retard", dated { it < today }.filterNot { it.isNote }),
                Section("Aujourd'hui", dated { it == today }),
                Section("À venir", dated { it > today }),
                Section("Sans date", open.filter { it.at == null }.sortedByDescending { it.createdAt }),
                Section("Passé", dated { it < today }.filter { it.isNote }),
            )
        }
    }
    return (sections + Section("Terminé", done.sortedByDescending { (it as FeedEntry.Own).item.updatedAt }))
        .filter { it.entries.isNotEmpty() }
}

/** Entrées d'un jour du calendrier. Une note sans date compte le jour où elle a été prise. */
internal fun dayEntries(feed: List<FeedEntry>, day: LocalDate, zone: ZoneId): List<FeedEntry> =
    feed.filter { it.isOn(day, zone) || (it.at == null && it.isNote && it.createdAt.toDay(zone) == day) }
        .sortedWith(byDate)

/**
 * Ce qui a une date, jour par jour, de [today] à [until] inclus. Les jours vides n'y sont pas.
 * Un événement de plusieurs jours n'apparaît qu'une fois : le premier jour, ou aujourd'hui s'il a déjà commencé.
 */
internal fun agendaDays(feed: List<FeedEntry>, today: LocalDate, until: LocalDate, zone: ZoneId): List<Pair<LocalDate, List<FeedEntry>>> =
    feed.filter { it.at != null && (it as? FeedEntry.Own)?.item?.done != true }.mapNotNull { entry ->
        val first = (entry as? FeedEntry.Event)?.event?.firstDay ?: entry.at!!.toDay(zone)
        val last = (entry as? FeedEntry.Event)?.event?.lastDay ?: first
        if (last < today || first > until) null else maxOf(first, today) to entry
    }.groupBy({ it.first }, { it.second }).toSortedMap().map { (day, entries) -> day to entries.sortedWith(byDate) }

/** Au-delà, les tâches sont repliées : une longue liste ne doit pas peser. */
private const val CALM_TASKS = 3

/**
 * Ce qui reste visible un jour donné ; le reste attend sous un bouton.
 * Tout ce qui a une heure ce jour-là reste affiché, avec les trois autres tâches les plus importantes.
 */
internal fun calm(entries: List<FeedEntry>, day: LocalDate, zone: ZoneId): List<FeedEntry> {
    fun canWait(entry: FeedEntry) = (entry is FeedEntry.Own || entry is FeedEntry.Reminder) && !(entry.hasTime && entry.at?.toDay(zone) == day)
    val kept = entries.filter(::canWait).sortedWith(byImportance).take(CALM_TASKS).toSet()
    return entries.filter { !canWait(it) || it in kept }
}

/** Tous les mots doivent être présents, sans tenir compte de la casse ni des accents. */
internal fun matches(entry: FeedEntry, query: String): Boolean {
    val own = entry as? FeedEntry.Own
    val text = plain(listOf(entry.title, own?.item?.details, own?.author, own?.people?.joinToString(" ") { it.name }).joinToString(" ") { it.orEmpty() })
    return plain(query).split(' ').all { it in text }
}

/** Minuscules, sans accents, espaces simples. */
internal fun plain(text: String) =
    java.text.Normalizer.normalize(text.trim().lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").replace(Regex("\\s+"), " ")

val Importance.label: String
    get() = when (this) {
        Importance.LOW -> "Basse"
        Importance.NORMAL -> "Normale"
        Importance.HIGH -> "Haute"
    }
