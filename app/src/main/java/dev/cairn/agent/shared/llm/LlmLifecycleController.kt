package dev.cairn.agent.shared.llm

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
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
    private val bridge: LlamaCppBridge,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
) : ComponentCallbacks2 {

    private val mutex = Mutex()
    private val modelPath = AtomicLong(0) // 0 = non configuré, sinon hash du chemin
    private var unloadJob: Job? = null
    private val loaded = AtomicBoolean(false)

    private val unloadDelayMs = 45_000L // 45 secondes
    private val minFreeMemBytes = 2_400L * 1024 * 1024 // 2,4 Go requis

    init {
        context.registerComponentCallbacks(this)
    }

    /** Configure le chemin du modèle .gguf. */
    fun configureModel(path: String) {
        modelPath.set(path.hashCode().toLong())
    }

    /** Charge le modèle si pas déjà chargé. Retourne false si RAM insuffisante. */
    suspend fun ensureLoaded(): Boolean = mutex.withLock {
        if (loaded.get()) {
            cancelUnloadTimer()
            return true
        }
        val path = getModelPath() ?: return false
        if (!hasEnoughRam()) return false

        return try {
            bridge.loadModel(path, ctxSize = 2048, threads = 4)
            loaded.set(true)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Génère une réponse. Charge le modèle à la demande. */
    suspend fun generate(systemPrompt: String, userPrompt: String, temp: Float = 0.2f): String? {
        if (!ensureLoaded()) return null
        return try {
            val result = bridge.generate(systemPrompt, userPrompt, temp)
            scheduleUnload()
            result
        } catch (e: Exception) {
            scheduleUnload()
            null
        }
    }

    /** Programme le déchargement après 45 s d'inactivité. */
    private fun scheduleUnload() {
        cancelUnloadTimer()
        unloadJob = scope.launch {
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
        scope.launch {
            mutex.withLock {
                if (loaded.get()) {
                    bridge.unloadModel()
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

    private fun getModelPath(): String? {
        // Pour l'instant, stub : retourne un chemin factice
        // En production, lire depuis les SharedPreferences ou SAF
        return "/sdcard/Download/model.gguf"
    }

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
