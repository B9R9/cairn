package dev.cairn.agent.shared.llm

import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.llm.contracts.ActionParams
import dev.cairn.agent.shared.llm.contracts.IntentType
import dev.cairn.agent.shared.orchestrator.LlmEnginePort
import dev.cairn.agent.shared.orchestrator.LlmRequest

/**
 * Fake LLM engine pour les tests du cascade.
 * Retourne des ActionIntent pré-définis basés sur des patterns dans le prompt.
 * Permet de tester le cascade Niveau 0 → 1 sans dépendance native.
 */
class FakeLocalLlmEngine(
    private val responses: Map<String, ActionIntent> = defaultResponses(),
    private val defaultIntent: ActionIntent = ActionIntent(
        intent = IntentType.CREATE_NOTE,
        confidence = 0.9f,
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
                intent = IntentType.CREATE_REMINDER,
                confidence = 0.92f,
                params = ActionParams(
                    title = "Rendez-vous",
                    datetimeIso = "2026-12-20T14:30:00+01:00",
                ),
            ),
            "porvoo" to ActionIntent(
                intent = IntentType.OPEN_ROUTE,
                confidence = 0.88f,
                params = ActionParams(destination = "Porvoo"),
            ),
            "note" to ActionIntent(
                intent = IntentType.CREATE_NOTE,
                confidence = 0.95f,
                params = ActionParams(rawText = "note de test"),
            ),
        )
    }
}
