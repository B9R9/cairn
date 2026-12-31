package dev.cairn.agent.domains.items

import androidx.compose.runtime.saveable.listSaver
import dev.cairn.agent.domains.agenda.CalendarEventDraft
import dev.cairn.agent.domains.agenda.Confidence
import dev.cairn.agent.domains.departure.DepartureChecklists
import dev.cairn.agent.domains.departure.DepartureContext
import dev.cairn.agent.domains.departure.DeparturePlanEntity
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.apps.app
import dev.cairn.agent.domains.kitchen.KitchenTarget
import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.modules.moduleOf
import dev.cairn.agent.domains.modules.typeOf
import dev.cairn.agent.domains.sharing.ME
import dev.cairn.agent.domains.sharing.PersonEntity
import dev.cairn.agent.domains.sharing.PersonRole
import dev.cairn.agent.domains.sharing.recognizePeople
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONObject

internal enum class EntryKind(val label: String) {
    NOTE("Note"), ACTION("Action"), EVENT("Rendez-vous"), DEPARTURE("Départ"),
    // Rangés dans Coursy.
    SHOPPING(KitchenTarget.LIST.label), MEAL(KitchenTarget.MEAL.label), PANTRY(KitchenTarget.PANTRY.label),
    // Confiée à une app du catalogue.
    CARD("Fiche");

    val kitchen: KitchenTarget?
        get() = when (this) {
            SHOPPING -> KitchenTarget.LIST
            MEAL -> KitchenTarget.MEAL
            PANTRY -> KitchenTarget.PANTRY
            else -> null
        }

    companion object {
        fun of(target: KitchenTarget) = entries.first { it.kitchen == target }
    }
}

/** Contenu du formulaire d'ajout et de modification, commun à tous les types. */
internal data class EntryForm(
    val kind: EntryKind = EntryKind.NOTE,
    val title: String = "",
    val details: String = "",
    val importance: Importance = Importance.NORMAL,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val durationMin: Long = 60,
    val location: String = "",
    val context: DepartureContext = DepartureContext.GENERAL,
    /** Un élément par ligne. */
    val checklist: String = DepartureChecklists.defaults(DepartureContext.GENERAL).joinToString("\n"),
    val source: ItemSource = ItemSource.MANUAL,
    val shared: Boolean = false,
    /** Rôles choisis à la main ; null : personne écartée. Ils passent avant ceux que Cairn reconnaît. */
    val people: Map<Long, PersonRole?> = emptyMap(),
    /** Pour une action ou un rendez-vous daté ; [date] en est la prochaine fois. */
    val repeat: Repeat? = null,
    /** Pour [EntryKind.CARD] seulement. */
    val card: Card? = null,
) {
    /** L'app qui recevra cette entrée. */
    val app: MiniApp get() = card?.let(::moduleOf)?.app ?: kind.app
    val label: String get() = card?.let { typeOf(it.type) }?.label ?: kind.label

    /** Rôles à afficher et à enregistrer, limités aux personnes de [known]. */
    fun roles(known: List<PersonEntity>): Map<Long, PersonRole> {
        val all = recognizePeople(title + "\n" + details, known) + people
        return known.mapNotNull { person -> all[person.id]?.let { person.id to it } }.toMap()
    }

    /** Tout ce qui a été dit : une dictée sur plusieurs lignes déborde dans les détails. */
    val text get() = listOf(title, details).filter { it.isNotBlank() }.joinToString("\n")

    fun millis(zone: ZoneId): Long? =
        date?.atTime(time ?: LocalTime.MIDNIGHT)?.atZone(zone)?.toInstant()?.toEpochMilli()

    val repeats get() = kind == EntryKind.ACTION || kind == EntryKind.EVENT

    /** Répétition à enregistrer. */
    private val rule get() = repeat?.takeIf { repeats && date != null }?.on(date!!)?.toRule()

    fun withDate(next: LocalDate?) = copy(date = next, repeat = next?.let { repeat?.movedTo(it) })

    /** Sans date, la première fois est aujourd'hui. */
    fun withRepeat(next: Repeat?, today: LocalDate): EntryForm {
        if (next == null) return copy(repeat = null)
        val from = date ?: today
        return next.on(from).let { copy(repeat = it, date = it.first(from)) }
    }

    /** Ce qui empêche d'enregistrer, ou null. */
    fun problem(now: Long, zone: ZoneId): String? = when {
        title.isBlank() -> "Écris une description courte."
        kind == EntryKind.NOTE || kind == EntryKind.ACTION || kind == EntryKind.CARD || kind.kitchen != null -> null
        date == null || time == null -> "Choisis une date et une heure."
        kind == EntryKind.DEPARTURE && millis(zone)!! <= now -> "Cette heure de départ est déjà passée."
        else -> null
    }

    /** Changer de contexte remplace la checklist, sauf si elle a été personnalisée. */
    fun withContext(next: DepartureContext): EntryForm {
        val untouched = checklist == DepartureChecklists.defaults(context).joinToString("\n")
        return copy(
            context = next,
            checklist = if (untouched) DepartureChecklists.defaults(next).joinToString("\n") else checklist,
        )
    }

    /** Applique la date reconnue dans le titre. Une note avec date et heure devient un rendez-vous. */
    fun withDetected(draft: CalendarEventDraft, zone: ZoneId): EntryForm {
        val start = OffsetDateTime.parse(draft.startIso).atZoneSameInstant(zone)
        val hasTime = draft.confidence == Confidence.FULL
        return copy(
            kind = if (kind == EntryKind.NOTE && hasTime) EntryKind.EVENT else kind,
            title = draft.title.capitalized(),
            date = start.toLocalDate(),
            time = if (hasTime) start.toLocalTime() else null,
            durationMin = draft.durationMin,
            location = draft.location ?: location,
        )
    }

    /** Texte dicté ou collé : il remplit le titre s'il est vide, sinon il s'ajoute aux détails. */
    fun withText(text: String, from: ItemSource): EntryForm {
        if (title.isNotBlank()) return copy(details = listOf(details, text.trim()).filter { it.isNotBlank() }.joinToString("\n"))
        val (first, rest) = splitNoteText(text)
        return copy(title = first, details = listOf(rest, details).filter { it.isNotBlank() }.joinToString("\n"), source = from)
    }

    fun newItem(parentId: Long?, zone: ZoneId) = NewItem(
        kind = if (kind == EntryKind.NOTE) ItemKind.NOTE else ItemKind.ACTION,
        title = title, details = details, importance = importance,
        dueAt = millis(zone), dueHasTime = time != null, parentId = parentId, source = source, shared = shared, repeat = rule,
    )

    fun applyTo(item: ItemEntity, zone: ZoneId) = item.copy(
        title = title.trim(), details = details.trim(), importance = importance,
        dueAt = millis(zone), dueHasTime = date != null && time != null, shared = shared, repeat = rule,
    )

    fun draft(zone: ZoneId) = CalendarEventDraft(
        title = title.trim(),
        // Android attend que la première fois suive la règle.
        startIso = (repeat?.on(date!!)?.first(date) ?: date!!).atTime(time!!).atZone(zone).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
        durationMin = durationMin,
        location = location.trim().ifEmpty { null },
        repeat = rule,
    )

    /** [before] : départ modifié, dont les éléments déjà cochés le restent. */
    fun plan(before: DeparturePlanEntity?, zone: ZoneId): DeparturePlanEntity {
        val checked = before?.let { plan -> DepartureChecklists.items(plan.checklistCsv).filter { it.checked } }.orEmpty()
        // La virgule sépare les éléments en base.
        val labels = checklist.lines().map { it.replace(',', ' ').trim() }.filter { it.isNotEmpty() }
        val csv = checked.fold(DepartureChecklists.toCsv(labels)) { csv, item ->
            DepartureChecklists.setChecked(csv, item.label, true)
        }
        val base = before ?: DeparturePlanEntity(label = "", contextType = context, departureTimeMillis = 0, checklistCsv = "")
        return base.copy(
            label = title.trim(), contextType = context, departureTimeMillis = millis(zone)!!, checklistCsv = csv,
        )
    }

    /** Relu par [fromStrings]. */
    fun toStrings() = listOf(
        kind.name, title, details, importance.name, date?.toString().orEmpty(),
        time?.toString().orEmpty(), "$durationMin", location, context.name, checklist, source.name,
        "$shared", people.entries.joinToString(",") { (id, role) -> "$id:${role?.name.orEmpty()}" },
        repeat?.toRule().orEmpty(), card?.toJson()?.toString().orEmpty(),
    )

    companion object {
        fun of(card: Card, source: ItemSource) = EntryForm(EntryKind.CARD, card.title, source = source, card = card)

        /** Null pour un rappel, qui se modifie dans son app, et pour un événement de l'agenda. */
        fun of(entry: FeedEntry, zone: ZoneId, known: List<PersonEntity>): EntryForm? {
            val at = entry.at?.let { Instant.ofEpochMilli(it).atZone(zone) }
            val date = at?.toLocalDate()
            val time = at?.toLocalTime()?.takeIf { entry.hasTime }
            return when (entry) {
                is FeedEntry.Own -> EntryForm(
                    kind = if (entry.item.kind == ItemKind.NOTE) EntryKind.NOTE else EntryKind.ACTION,
                    title = entry.item.title, details = entry.item.details, importance = entry.item.importance,
                    date = date, time = time, source = entry.item.source, shared = entry.item.shared,
                    // Une personne citée mais écartée à l'enregistrement ne doit pas revenir d'elle-même.
                    people = recognizePeople(entry.item.title + "\n" + entry.item.details, known).mapValues { null } +
                        entry.people.filter { it.personId != ME }.associate { it.personId to it.role },
                    repeat = Repeat.parse(entry.item.repeat),
                )
                is FeedEntry.Proposal -> EntryForm(
                    kind = EntryKind.EVENT, title = entry.draft.title, date = date, time = time,
                    durationMin = entry.draft.durationMin, location = entry.draft.location.orEmpty(),
                    repeat = Repeat.parse(entry.draft.repeat),
                )
                is FeedEntry.Departure -> EntryForm(
                    kind = EntryKind.DEPARTURE, title = entry.plan.label, date = date, time = time,
                    context = entry.plan.contextType,
                    checklist = DepartureChecklists.fromCsv(entry.plan.checklistCsv).joinToString("\n"),
                )
                is FeedEntry.Event, is FeedEntry.Reminder -> null
            }
        }

        val Saver = listSaver<EntryForm, String>(save = { it.toStrings() }, restore = ::fromStrings)

        fun fromStrings(it: List<String>) = EntryForm(
            EntryKind.valueOf(it[0]), it[1], it[2], Importance.valueOf(it[3]),
            it[4].ifEmpty { null }?.let(LocalDate::parse), it[5].ifEmpty { null }?.let(LocalTime::parse),
            it[6].toLong(), it[7], DepartureContext.valueOf(it[8]), it[9], ItemSource.valueOf(it[10]),
            it[11].toBoolean(),
            it[12].split(',').filter(String::isNotEmpty).associate { entry ->
                val (id, role) = entry.split(':')
                id.toLong() to role.ifEmpty { null }?.let(PersonRole::valueOf)
            },
            // Absent des conversations enregistrées avant les répétitions.
            Repeat.parse(it.getOrNull(13)),
            it.getOrNull(14)?.ifEmpty { null }?.let { json -> Card.fromJson(JSONObject(json)) },
        )
    }
}

internal val DepartureContext.label: String
    get() = when (this) {
        DepartureContext.GRAVEL -> "Gravel"
        DepartureContext.WORK -> "Travail"
        DepartureContext.FAMILY -> "Famille"
        DepartureContext.GENERAL -> "Autre"
    }
