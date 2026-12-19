package dev.cairn.agent.app

import android.app.Application
import dev.cairn.agent.Checks
import dev.cairn.agent.domains.agenda.AndroidCalendarWriter
import dev.cairn.agent.domains.agenda.ParseFrenchEvent
import dev.cairn.agent.domains.agenda.ScheduleEventRoute
import dev.cairn.agent.domains.capture.CaptureQuickNote
import dev.cairn.agent.domains.capture.CaptureRoute
import dev.cairn.agent.domains.capture.IndexVaultNotes
import dev.cairn.agent.shared.vault.SafVaultGateway
import dev.cairn.agent.shared.db.CairnDatabase
import dev.cairn.agent.shared.llm.LlmBridge
import dev.cairn.agent.shared.llm.LlmLifecycleController
import dev.cairn.agent.shared.llm.LocalLlmEngine
import dev.cairn.agent.shared.orchestrator.DeterministicRouter
import dev.cairn.agent.shared.orchestrator.WaterfallOrchestrator

/** Adaptateur entre le bridge natif (:llm-native) et l'interface LlmBridge (module app). */
private class NativeLlmBridgeAdapter(
    private val native: dev.cairn.agent.llm.jni.LlamaCppBridge,
) : LlmBridge {
    override fun loadModel(path: String, ctxSize: Int, threads: Int): Long =
        native.loadModel(path, ctxSize, threads)
    override fun generate(handle: Long, systemPrompt: String, userPrompt: String, temp: Float, maxTokens: Int): String =
        native.generate(handle, systemPrompt, userPrompt, temp, maxTokens)
    override fun abort(handle: Long) = native.abort(handle)
    override fun unloadModel(handle: Long) = native.unloadModel(handle)
}

/** Dépendances partagées de l'app, créées au premier usage. */
class CairnApp : Application() {
    val database by lazy { CairnDatabase.get(this) }

    val vault by lazy { SafVaultGateway(this) { Checks.vaultUri(this) } }
    val indexVault by lazy { IndexVaultNotes(vault, database.vaultFtsDao()) }
    val captureNote by lazy { CaptureQuickNote(vault, indexVault) }

    val calendarWriter by lazy { AndroidCalendarWriter(this) }
    val parseFrenchEvent by lazy { ParseFrenchEvent() }

    // LLM local (Niveau 1) — bridge natif dans :llm-native
    private val nativeBridge by lazy { dev.cairn.agent.llm.jni.LlamaCppBridge() }
    val llmBridge: LlmBridge by lazy { NativeLlmBridgeAdapter(nativeBridge) }
    val llmLifecycle by lazy {
        LlmLifecycleController(
            context = this,
            bridge = llmBridge,
            scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default),
        )
    }
    val llmEngine by lazy { LocalLlmEngine(llmLifecycle) }

    /** Chaque domaine ajoute ici sa route, par ordre de priorité. */
    val orchestrator by lazy {
        WaterfallOrchestrator(
            DeterministicRouter(
                listOf(
                    CaptureRoute(captureNote),
                    ScheduleEventRoute(parseFrenchEvent, database),
                )
            ),
            llm = llmEngine, // Niveau 1 activé (stub)
            noteFallback = { text ->
                // Fallback CREATE_NOTE : sauvegarde la note brute dans le vault
                when (val result = captureNote.capture(text, dev.cairn.agent.domains.capture.CaptureSource.TEXT)) {
                    is dev.cairn.agent.domains.capture.CaptureResult.Saved -> result.path
                    else -> null
                }
            },
        )
    }
}
