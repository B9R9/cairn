package dev.cairn.agent.shared.llm

/**
 * Pont JNI vers llama.cpp (stub pour l'instant).
 * Implémente LlmBridge pour être mockable en test.
 */
class LlamaCppBridge : LlmBridge {

    companion object {
        init {
            System.loadLibrary("cairn_llm")
        }
    }

    private external fun nativeLoadModel(path: String, ctxSize: Int, threads: Int): Long
    private external fun nativeGenerate(
        handle: Long,
        systemPrompt: String,
        userPrompt: String,
        temp: Float,
        maxTokens: Int,
    ): String
    private external fun nativeAbort(handle: Long)
    private external fun nativeUnloadModel(handle: Long)

    override fun loadModel(path: String, ctxSize: Int, threads: Int): Long =
        nativeLoadModel(path, ctxSize, threads)

    override fun generate(
        handle: Long,
        systemPrompt: String,
        userPrompt: String,
        temp: Float,
        maxTokens: Int,
    ): String = nativeGenerate(handle, systemPrompt, userPrompt, temp, maxTokens)

    override fun abort(handle: Long) = nativeAbort(handle)

    override fun unloadModel(handle: Long) = nativeUnloadModel(handle)
}
