package dev.cairn.agent.shared.llm

/** Contrat du pont natif LLM, mockable en test. */
interface LlmBridge {
    fun loadModel(path: String, ctxSize: Int, threads: Int): Long
    fun generate(handle: Long, systemPrompt: String, userPrompt: String, temp: Float, maxTokens: Int): String
    fun abort(handle: Long)
    fun unloadModel(handle: Long)
}
