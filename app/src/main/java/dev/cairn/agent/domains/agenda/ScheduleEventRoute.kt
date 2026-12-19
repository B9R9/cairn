package dev.cairn.agent.domains.agenda

import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.db.PendingActionEntity
import dev.cairn.agent.shared.db.PendingActionStatus
import dev.cairn.agent.shared.db.PendingActionType
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.DeterministicRoute
import dev.cairn.agent.shared.orchestrator.RouteMatch
import org.json.JSONObject

/**
 * Route Niveau 0 : détecte les expressions temporelles FR et enregistre
 * une entrée CALENDAR_EVENT dans pending_actions pour validation 1-tap.
 */
class ScheduleEventRoute(
    private val parser: ParseFrenchEvent,
    private val database: CairnDatabase,
) : DeterministicRoute {

    private val keywords = listOf(
        "rdv", "agenda", "réunion", "evenement", "événement", "rendez-vous",
        "départ", "depart", "partir", "départs", "departs",
    )

    override fun match(input: String): RouteMatch? {
        val lower = input.lowercase()
        val hasKeyword = keywords.any { lower.contains(it) }
        val hasDateTime = parser.parse(input) != null
        return if (hasKeyword || hasDateTime) RouteMatch(input) else null
    }

    override suspend fun run(match: RouteMatch): CairnResult {
        val draft = parser.parse(match.input) ?: return CairnResult.Error("Impossible de parser la date.")

        if (draft.confidence == Confidence.PARTIAL) {
            return CairnResult.Error(
                "Date ou heure ambiguë. Précise un jour et une heure (ex: 'RDV dentiste demain à 14h30')."
            )
        }

        val payload = JSONObject().apply {
            put("title", draft.title)
            put("startIso", draft.startIso)
            put("durationMin", draft.durationMin)
            draft.location?.let { put("location", it) }
        }.toString()

        val action = PendingActionEntity(
            type = PendingActionType.CALENDAR_EVENT,
            payloadJson = payload,
            status = PendingActionStatus.PENDING,
            createdAt = System.currentTimeMillis(),
        )
        val id = database.pendingActionDao().insert(action)
        return CairnResult.PendingAction(
            actionId = id,
            message = "Événement préparé : ${draft.title}. Valide dans la carte ci-dessous.",
        )
    }
}
