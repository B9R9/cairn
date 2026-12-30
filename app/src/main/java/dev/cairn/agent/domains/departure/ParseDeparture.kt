package dev.cairn.agent.domains.departure

import dev.cairn.agent.domains.agenda.Confidence
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.DeterministicRoute
import dev.cairn.agent.shared.orchestrator.RouteMatch
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

sealed interface ParsedDeparture {
    data class Ready(val plan: DeparturePlanEntity) : ParsedDeparture
    data class Invalid(val message: String) : ParsedDeparture
}

/** « départ gravel demain à 8h30 » → départ avec la checklist de son contexte. */
class ParseDeparture(
    private val parser: ParseFrenchEvent,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    /** [context] null : déduit des mots du texte. */
    fun parse(text: String, context: DepartureContext? = null): ParsedDeparture {
        val draft = parser.parse(text)
        if (draft == null || draft.confidence == Confidence.PARTIAL) {
            return ParsedDeparture.Invalid("Précise une heure. Ex : « départ pour Porvoo demain à 9h ».")
        }
        val now = ZonedDateTime.now(clock)
        var start = OffsetDateTime.parse(draft.startIso).atZoneSameInstant(clock.zone)
        // « départ à 8h » dit le soir vise le lendemain.
        val saysToday = text.contains("aujourd", ignoreCase = true)
        if (!start.isAfter(now) && start.toLocalDate() == now.toLocalDate() && !saysToday) {
            start = start.plusDays(1)
        }
        if (!start.isAfter(now)) return ParsedDeparture.Invalid("Cette heure est déjà passée.")

        val type = context ?: detectContext(text)
        return ParsedDeparture.Ready(
            DeparturePlanEntity(
                label = draft.title.replaceFirstChar { it.titlecase(Locale.FRENCH) },
                contextType = type,
                departureTimeMillis = start.toInstant().toEpochMilli(),
                checklistCsv = DepartureChecklists.toCsv(DepartureChecklists.defaults(type)),
            )
        )
    }

    fun describe(plan: DeparturePlanEntity): String {
        val time = Instant.ofEpochMilli(plan.departureTimeMillis).atZone(clock.zone)
        return "${plan.label}, ${WHEN.format(time)}"
    }

    internal fun detectContext(text: String): DepartureContext {
        val words = text.lowercase(Locale.FRENCH).split(Regex("[^\\p{L}]+")).toSet()
        return CONTEXT_WORDS.entries.firstOrNull { (_, keys) -> keys.any(words::contains) }?.key
            ?: DepartureContext.GENERAL
    }

    private companion object {
        val WHEN: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM 'à' HH:mm", Locale.FRENCH)
        val CONTEXT_WORDS = mapOf(
            DepartureContext.GRAVEL to setOf("gravel", "vélo", "velo"),
            DepartureContext.WORK to setOf("travail", "boulot", "bureau"),
            DepartureContext.FAMILY to setOf("famille", "enfants", "école", "ecole"),
        )
    }
}

/** Texte qui commence par « départ », « partir » ou « je pars » : programme un départ, sans LLM. */
class DepartureRoute(
    private val parse: ParseDeparture,
    private val departures: ManageDepartures,
) : DeterministicRoute {
    override fun match(input: String): RouteMatch? = if (COMMAND.containsMatchIn(input)) RouteMatch(input) else null

    override suspend fun run(match: RouteMatch): CairnResult = when (val parsed = parse.parse(match.input)) {
        is ParsedDeparture.Invalid -> CairnResult.Error(parsed.message)
        is ParsedDeparture.Ready -> {
            val plan = departures.create(parsed.plan)
            val late = if (departures.remindersAreExact) "" else
                " Rappels approximatifs : autorise les alarmes exactes dans Réglages → Diagnostic système."
            CairnResult.Success("Départ programmé : ${parse.describe(plan)}.$late")
        }
    }

    private companion object {
        val COMMAND = Regex("^\\s*(?:départ|depart|partir|je pars)(?=\\s|$)", RegexOption.IGNORE_CASE)
    }
}
