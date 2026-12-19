package dev.cairn.agent.shared.llm

/** Contrat du pont natif LLM, mockable en test. Implémenté par le module :llm-native. */
interface LlmBridge {
    fun loadModel(path: String, ctxSize: Int, threads: Int): Long
    fun generate(handle: Long, systemPrompt: String, userPrompt: String, temp: Float, maxTokens: Int): String
    fun abort(handle: Long)
    fun unloadModel(handle: Long)
}
