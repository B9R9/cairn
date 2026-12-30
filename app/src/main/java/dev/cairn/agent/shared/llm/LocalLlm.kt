package dev.cairn.agent.shared.llm

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Un LLM qui tourne sur le téléphone. */
internal interface LocalLlm {
    /** Charge [model] en mémoire, s'il ne l'est pas déjà. Prend plusieurs secondes. */
    suspend fun load(model: File, gpu: Boolean)

    /** Charge [model] au besoin. Chaque appel est indépendant : rien n'est retenu du précédent. */
    suspend fun reply(model: File, gpu: Boolean, instructions: String, message: String): String

    /** Interrompt la réponse en cours. */
    fun interrupt()

    /** Rend la mémoire, plusieurs centaines de mégaoctets. */
    suspend fun release()
}

/** [cache] : poids préparés pour ce téléphone, qui accélèrent les chargements suivants. */
internal class LiteRtLlm(private val cache: File) : LocalLlm {
    /** Un seul appel natif à la fois : fermer le moteur pendant une réponse ferait planter l'app. */
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loaded: Pair<File, Boolean>? = null
    @Volatile private var talking: Conversation? = null

    override suspend fun load(model: File, gpu: Boolean) = locked { open(model, gpu) }

    private fun open(model: File, gpu: Boolean) {
        if (loaded == model to gpu) return
        close()
        cache.mkdirs()
        val next = Engine(EngineConfig(model.path, if (gpu) Backend.GPU() else Backend.CPU(), maxNumTokens = MAX_TOKENS, cacheDir = cache.path))
        try {
            next.initialize()
        } catch (e: Throwable) {
            runCatching { next.close() }
            throw e
        }
        engine = next
        loaded = model to gpu
    }

    override suspend fun reply(model: File, gpu: Boolean, instructions: String, message: String): String = locked {
        open(model, gpu)
        val config = ConversationConfig(
            systemInstruction = Contents.of(instructions),
            // Toujours la réponse la plus probable : la même phrase donne le même résultat.
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0),
            maxOutputToken = MAX_REPLY_TOKENS,
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )
        checkNotNull(engine) { "Modèle non chargé" }.createConversation(config).use {
            talking = it
            try {
                it.sendMessage(message).toString()
            } finally {
                talking = null
            }
        }
    }

    override fun interrupt() {
        // La conversation peut se fermer au même moment.
        runCatching { talking?.cancelProcess() }
    }

    override suspend fun release() = locked { close() }

    private fun close() {
        engine?.close()
        engine = null
        loaded = null
    }

    private suspend fun <T> locked(block: () -> T): T = mutex.withLock { withContext(Dispatchers.IO) { block() } }

    private companion object {
        const val MAX_TOKENS = 2048
        const val MAX_REPLY_TOKENS = 300
    }
}
