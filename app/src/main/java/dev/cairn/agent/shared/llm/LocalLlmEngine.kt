package dev.cairn.agent.shared.llm

import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.llm.contracts.ActionIntentMapper
import dev.cairn.agent.shared.llm.contracts.ActionType
import dev.cairn.agent.shared.llm.contracts.LlmClassificationValidator
import dev.cairn.agent.shared.llm.contracts.NoteCategory
import dev.cairn.agent.shared.orchestrator.LlmEnginePort
import dev.cairn.agent.shared.orchestrator.LlmRequest

/**
 * Implémentation Niveau 1 : LLM local via LlmLifecycleController.
 * Parse la réponse du LLM en LlmClassificationDto validé,
 * puis mappe en ActionIntent avec actions injectées par ActionPolicy.
 * En cas d'échec, retourne un CREATE_NOTE (SAVE_NOTE) avec le texte brut.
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

        // Valide la réponse JSON en LlmClassificationDto
        return when (val validation = LlmClassificationValidator.validate(response)) {
            is LlmClassificationValidator.ValidationResult.Valid -> {
                // Mappe le DTO en ActionIntent avec actions injectées
                when (val mapping = ActionIntentMapper.map(validation.dto, rawText = request.prompt)) {
                    is ActionIntentMapper.MappingResult.Success -> Result.success(mapping.intent)
                    is ActionIntentMapper.MappingResult.Failure -> fallbackNote(request.prompt)
                }
            }
            is LlmClassificationValidator.ValidationResult.Invalid -> {
                // Fallback : CREATE_NOTE avec le texte brut
                fallbackNote(request.prompt)
            }
        }
    }

    private fun fallbackNote(text: String): Result<ActionIntent> = Result.success(
        ActionIntent(
            category = NoteCategory.AUTRE,
            confidence = 1.0f,
            actions = listOf(ActionType.SAVE_NOTE),
            params = dev.cairn.agent.shared.llm.contracts.ActionParams(rawText = text),
        )
    )
}
