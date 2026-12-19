package dev.cairn.agent.shared.llm

/**
 * Pont JNI vers llama.cpp (stub pour l'instant).
 * Charge un modèle .gguf, génère du texte, et libère la mémoire native.
 */
class LlamaCppBridge {

    companion object {
        init {
            System.loadLibrary("cairn_llm")
        }
    }

    external fun nativeLoadModel(path: String, ctxSize: Int, threads: Int): Long
    external fun nativeGenerate(
        handle: Long,
        systemPrompt: String,
        userPrompt: String,
        temp: Float,
        maxTokens: Int,
    ): String
    external fun nativeAbort(handle: Long)
    external fun nativeUnloadModel(handle: Long)

    private var handle: Long? = null

    /** Charge le modèle .gguf. Thread-safe : un seul modèle à la fois. */
    @Synchronized
    fun loadModel(path: String, ctxSize: Int = 2048, threads: Int = 4): Long {
        if (handle != null) return handle!!
        val h = nativeLoadModel(path, ctxSize, threads)
        handle = h
        return h
    }

    /** Génère une réponse. Bloquant — à appeler depuis un dispatcher IO. */
    @Synchronized
    fun generate(systemPrompt: String, userPrompt: String, temp: Float = 0.2f, maxTokens: Int = 512): String {
        val h = handle ?: throw IllegalStateException("Modèle non chargé. Appelle loadModel d'abord.")
        return nativeGenerate(h, systemPrompt, userPrompt, temp, maxTokens)
    }

    /** Annule la génération en cours. */
    @Synchronized
    fun abort() {
        handle?.let { nativeAbort(it) }
    }

    /** Libère la mémoire native du modèle. */
    @Synchronized
    fun unloadModel() {
        handle?.let { nativeUnloadModel(it) }
        handle = null
    }

    val isLoaded: Boolean get() = handle != null
}
