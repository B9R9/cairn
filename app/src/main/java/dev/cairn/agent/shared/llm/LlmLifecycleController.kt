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
 * Contrôle le cycle de vie du modèle LLM local selon la spec Cairn :
 * - Chargement paresseux au premier besoin (Mutex séquentiel)
 * - Déchargement auto après TTL d'inactivité (défaut 180s = 3 min)
 * - Déchargement immédiat sur onTrimMemory()
 * - Vérif RAM : availMem > estimatedRam + 800 Mo marge + !lowMemory
 * - nCtx paramétrable 1024–2048
 * - Un seul modèle chargé à la fois : décharge avant de charger un autre
 */
class LlmLifecycleController(
    private val context: Context,
    private val bridge: LlmBridge,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val unloadDelayMs: Long = 180_000L, // 3 min (spec : 2–5 min)
    private val ramMarginBytes: Long = 800L * 1024 * 1024, // 800 Mo marge sécurité
    private val estimatedModelRamBytes: Long = 1_200L * 1024 * 1024, // ~1,2 Go pour 1.7B Q4
    private val modelPathProvider: () -> String? = { "/sdcard/Download/model.gguf" },
    private val nCtxProvider: () -> Int = { 1024 }, // Niveau 1 : routeur rapide
    private val threadsProvider: () -> Int = { 4 }, // Dimensity 7300 : 4× Cortex-A78
) : ComponentCallbacks2 {

    private val mutex = Mutex()
    private var unloadJob: Job? = null
    private val loaded = AtomicBoolean(false)
    private var handle: Long? = null
    private var currentModelPath: String? = null

    init {
        context.registerComponentCallbacks(this)
    }

    /** Configure le chemin du modèle .gguf. */
    fun configureModel(path: String) {
        // Le path est géré par modelPathProvider ; stub de compat
    }

    /** Charge le modèle si pas déjà chargé. Décharge l'ancien si chemin différent. */
    suspend fun ensureLoaded(): Boolean = mutex.withLock {
        val path = modelPathProvider() ?: return false

        // Si un modèle est déjà chargé avec un chemin différent, on le décharge
        if (loaded.get() && currentModelPath != path) {
            unloadInternal()
        }

        if (loaded.get()) {
            cancelUnloadTimer()
            return true
        }

        if (!hasEnoughRam()) return false

        val nCtx = nCtxProvider().coerceIn(1024, 2048)
        val threads = threadsProvider().coerceIn(1, 8)
        return try {
            handle = bridge.loadModel(path, ctxSize = nCtx, threads = threads)
            currentModelPath = path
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

    /** Programme le déchargement après TTL d'inactivité. */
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
            mutex.withLock { unloadInternal() }
        }
    }

    /** Décharge le modèle actuel (appelé sous mutex). */
    private fun unloadInternal() {
        if (loaded.get()) {
            handle?.let { bridge.unloadModel(it) }
            handle = null
            currentModelPath = null
            loaded.set(false)
        }
    }

    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            unload()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun onLowMemory() = unload()

    /** Vérifie availMem > estimatedRam + marge ET !lowMemory. */
    private fun hasEnoughRam(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val memInfo = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val required = estimatedModelRamBytes + ramMarginBytes
        return memInfo.availMem >= required && !memInfo.lowMemory
    }

    fun destroy() {
        context.unregisterComponentCallbacks(this)
        cancelUnloadTimer()
    }

    val isLoaded: Boolean get() = loaded.get()
    val currentPath: String? get() = currentModelPath
}
