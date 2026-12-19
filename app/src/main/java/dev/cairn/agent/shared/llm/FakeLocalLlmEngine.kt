package dev.cairn.agent.shared.llm

import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.llm.contracts.ActionParams
import dev.cairn.agent.shared.llm.contracts.ActionType
import dev.cairn.agent.shared.llm.contracts.NoteCategory
import dev.cairn.agent.shared.orchestrator.LlmEnginePort
import dev.cairn.agent.shared.orchestrator.LlmRequest

/**
 * Fake LLM engine pour les tests du cascade.
 * Retourne des ActionIntent pré-définis basé sur des patterns dans le prompt.
 * Permet de tester le cascade Niveau 0 → 1 sans dépendance native.
 */
class FakeLocalLlmEngine(
    private val responses: Map<String, ActionIntent> = defaultResponses(),
    private val defaultIntent: ActionIntent = ActionIntent(
        category = NoteCategory.AUTRE,
        confidence = 0.9f,
        actions = listOf(ActionType.SAVE_NOTE),
        params = ActionParams(rawText = "fake note"),
    ),
) : LlmEnginePort {

    override suspend fun generate(request: LlmRequest): Result<ActionIntent> {
        val prompt = request.prompt.lowercase()
        val intent = responses.entries.firstOrNull { (pattern, _) ->
            prompt.contains(pattern)
        }?.value ?: defaultIntent
        return Result.success(intent)
    }

    companion object {
        /** Responses par défaut pour les tests courants. */
        fun defaultResponses(): Map<String, ActionIntent> = mapOf(
            "rdv" to ActionIntent(
                category = NoteCategory.RENDEZ_VOUS,
                confidence = 0.92f,
                actions = listOf(ActionType.CREATE_CALENDAR_EVENT, ActionType.REMINDER_BEFORE),
                params = ActionParams(
                    title = "Rendez-vous",
                    datetimeIso = "2026-12-20T14:30:00+01:00",
                ),
            ),
            "porvoo" to ActionIntent(
                category = NoteCategory.VOYAGE,
                confidence = 0.88f,
                actions = listOf(
                    ActionType.FACILITATE_ROUTE,
                    ActionType.CHECK_WEATHER,
                    ActionType.DEPARTURE_REMINDER,
                ),
                params = ActionParams(
                    destination = "Porvoo",
                    datetimeIso = "2026-12-20T09:00:00+01:00",
                ),
            ),
            "note" to ActionIntent(
                category = NoteCategory.MEMO,
                confidence = 0.95f,
                actions = listOf(ActionType.SAVE_NOTE, ActionType.TAG_NOTE),
                params = ActionParams(
                    rawText = "note de test",
                    tags = listOf("memo"),
                ),
            ),
            "acheter" to ActionIntent(
                category = NoteCategory.ACHAT,
                confidence = 0.9f,
                actions = listOf(ActionType.ADD_TO_SHOPPING_LIST),
                params = ActionParams(items = listOf("pain", "lait")),
            ),
        )
    }
}
