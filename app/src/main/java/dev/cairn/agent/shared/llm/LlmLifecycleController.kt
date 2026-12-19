package dev.cairn.agent.shared.llm

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Contrôle le cycle de vie du modèle LLM local :
 * - Chargement paresseux au premier besoin (Mutex séquentiel)
 * - Déchargement auto après 45 s d'inactivité → 0 Mo RAM
 * - Déchargement immédiat sur onTrimMemory()
 */
class LlmLifecycleController(
    private val context: Context,
    private val bridge: LlmBridge,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val unloadDelayMs: Long = 45_000L,
    private val minFreeMemBytes: Long = 2_400L * 1024 * 1024,
    private val modelPathProvider: () -> String? = { "/sdcard/Download/model.gguf" },
) : ComponentCallbacks2 {

    private val mutex = Mutex()
    private var unloadJob: Job? = null
    private val loaded = AtomicBoolean(false)
    private var handle: Long? = null

    init {
        context.registerComponentCallbacks(this)
    }

    /** Configure le chemin du modèle .gguf. */
    fun configureModel(path: String) {
        // Le path est géré par modelPathProvider ; stub de compat
    }

    /** Charge le modèle si pas déjà chargé. Retourne false si RAM insuffisante. */
    suspend fun ensureLoaded(): Boolean = mutex.withLock {
        if (loaded.get()) {
            cancelUnloadTimer()
            return true
        }
        val path = modelPathProvider() ?: return false
        if (!hasEnoughRam()) return false

        return try {
            handle = bridge.loadModel(path, ctxSize = 2048, threads = 4)
            loaded.set(true)
            true
        } catch (e: Throwable) {
            false
        }
    }

    /** Génère une réponse. Charge le modèle à la demande. */
    suspend fun generate(systemPrompt: String, userPrompt: String, temp: Float = 0.2f): String? {
        if (!ensureLoaded()) return null
        val h = handle ?: return null
        return try {
            val result = bridge.generate(h, systemPrompt, userPrompt, temp, maxTokens = 512)
            scheduleUnload()
            result
        } catch (e: Throwable) {
            scheduleUnload()
            null
        }
    }

    /** Programme le déchargement après delay d'inactivité. */
    private fun scheduleUnload() {
        cancelUnloadTimer()
        unloadJob = scope.launch(dispatcher) {
            delay(unloadDelayMs)
            if (isActive) unload()
        }
    }

    private fun cancelUnloadTimer() {
        unloadJob?.cancel()
        unloadJob = null
    }

    /** Décharge immédiatement le modèle. */
    fun unload() {
        scope.launch(dispatcher) {
            mutex.withLock {
                if (loaded.get()) {
                    handle?.let { bridge.unloadModel(it) }
                    handle = null
                    loaded.set(false)
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            unload()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun onLowMemory() = unload()

    private fun hasEnoughRam(): Boolean {
        val memInfo = android.app.ActivityManager.MemoryInfo()
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        am.getMemoryInfo(memInfo)
        return memInfo.availMem >= minFreeMemBytes
    }

    fun destroy() {
        context.unregisterComponentCallbacks(this)
        cancelUnloadTimer()
    }

    val isLoaded: Boolean get() = loaded.get()
}
