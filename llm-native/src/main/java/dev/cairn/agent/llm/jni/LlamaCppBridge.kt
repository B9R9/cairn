package dev.cairn.agent.llm.jni

/**
 * Pont JNI vers llama.cpp (stub pour l'instant).
 * Réside dans le module :llm-native pour isoler le natif.
 * La library native est chargée paresseusement au premier appel.
 */
class LlamaCppBridge {

    private var libraryLoaded = false

    private fun ensureLibraryLoaded() {
        if (!libraryLoaded) {
            System.loadLibrary("cairn_llm")
            libraryLoaded = true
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

    fun loadModel(path: String, ctxSize: Int, threads: Int): Long {
        ensureLibraryLoaded()
        return nativeLoadModel(path, ctxSize, threads)
    }

    fun generate(
        handle: Long,
        systemPrompt: String,
        userPrompt: String,
        temp: Float,
        maxTokens: Int,
    ): String {
        ensureLibraryLoaded()
        return nativeGenerate(handle, systemPrompt, userPrompt, temp, maxTokens)
    }

    fun abort(handle: Long) {
        ensureLibraryLoaded()
        nativeAbort(handle)
    }

    fun unloadModel(handle: Long) {
        ensureLibraryLoaded()
        nativeUnloadModel(handle)
    }
}
