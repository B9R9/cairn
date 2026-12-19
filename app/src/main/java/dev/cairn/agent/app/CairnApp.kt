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
import dev.cairn.agent.shared.llm.LlamaCppBridge
import dev.cairn.agent.shared.llm.LlmLifecycleController
import dev.cairn.agent.shared.llm.LocalLlmEngine
import dev.cairn.agent.shared.orchestrator.DeterministicRouter
import dev.cairn.agent.shared.orchestrator.WaterfallOrchestrator

/** Dépendances partagées de l'app, créées au premier usage. */
class CairnApp : Application() {
    val database by lazy { CairnDatabase.get(this) }

    val vault by lazy { SafVaultGateway(this) { Checks.vaultUri(this) } }
    val indexVault by lazy { IndexVaultNotes(vault, database.vaultFtsDao()) }
    val captureNote by lazy { CaptureQuickNote(vault, indexVault) }

    val calendarWriter by lazy { AndroidCalendarWriter(this) }
    val parseFrenchEvent by lazy { ParseFrenchEvent() }

    // LLM local (Niveau 1) — stub JNI, modèle non configuré par défaut
    val llmBridge by lazy { LlamaCppBridge() }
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
