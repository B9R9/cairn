package dev.cairn.agent.shared.llm

import dev.cairn.agent.shared.orchestrator.LlmEnginePort
import dev.cairn.agent.shared.orchestrator.LlmRequest

/** Implémentation Niveau 1 : LLM local via LlamaCppBridge + LlmLifecycleController. */
class LocalLlmEngine(
    private val lifecycle: LlmLifecycleController,
) : LlmEnginePort {

    override suspend fun generate(request: LlmRequest): Result<String> {
        val response = lifecycle.generate(
            systemPrompt = CairnSystemPrompt.VALUE,
            userPrompt = request.prompt,
            temp = 0.2f,
        )
        return response?.let { Result.success(it) }
            ?: Result.failure(Exception("LLM non disponible (modèle non configuré ou RAM insuffisante)"))
    }
}
