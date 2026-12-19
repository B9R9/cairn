package dev.cairn.agent.shared.llm

import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.llm.contracts.ActionIntentValidator
import dev.cairn.agent.shared.llm.contracts.IntentType
import dev.cairn.agent.shared.orchestrator.LlmEnginePort
import dev.cairn.agent.shared.orchestrator.LlmRequest

/**
 * Implémentation Niveau 1 : LLM local via LlamaCppBridge + LlmLifecycleController.
 * Parse la réponse du LLM en ActionIntent JSON validé.
 * En cas d'échec de parsing/validation, retourne un CREATE_NOTE avec le texte brut.
 */
class LocalLlmEngine(
    private val lifecycle: LlmLifecycleController,
) : LlmEnginePort {

    override suspend fun generate(request: LlmRequest): Result<ActionIntent> {
        val response = lifecycle.generate(
            systemPrompt = CairnSystemPrompt.VALUE,
            userPrompt = request.prompt,
            temp = 0.2f,
        ) ?: return Result.failure(Exception("LLM non disponible"))

        // Valide la réponse JSON
        return when (val validation = ActionIntentValidator.validate(response)) {
            is ActionIntentValidator.ValidationResult.Valid -> Result.success(validation.intent)
            is ActionIntentValidator.ValidationResult.Invalid -> {
                // Fallback : CREATE_NOTE avec le texte brut
                Result.success(
                    ActionIntent(
                        intent = IntentType.CREATE_NOTE,
                        confidence = 1.0f,
                        params = dev.cairn.agent.shared.llm.contracts.ActionParams(rawText = request.prompt),
                    )
                )
            }
        }
    }
}
