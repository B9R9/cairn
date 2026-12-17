package dev.cairn.agent.shared.orchestrator

import kotlinx.coroutines.CancellationException

data class UserInput(val text: String)

sealed interface CairnResult {
    /** Commande traitée au Niveau 0. */
    data class Success(val message: String) : CairnResult

    /** Action enregistrée dans `pending_actions`, à valider par l'utilisateur. */
    data class PendingAction(val actionId: Long, val message: String) : CairnResult

    /** Réponse produite par un LLM (Niveau 1 ou 2). */
    data class LlmFallback(val text: String) : CairnResult

    data class Error(val message: String, val cause: Throwable? = null) : CairnResult
}

data class LlmRequest(val prompt: String)

/** Niveau 1 : LLM local. L'implémentation (C11) ne charge le modèle qu'au premier appel. */
interface LlmEnginePort {
    suspend fun generate(request: LlmRequest): Result<String>
}

/** Niveau 2 : LLM distant, optionnel. */
interface RemoteFallbackPort {
    suspend fun generate(request: LlmRequest): Result<String>
}

/** Cascade Niveau 0 → 1 → 2. Un port null est un niveau désactivé : rien n'est alloué. */
class WaterfallOrchestrator(
    private val router: DeterministicRouter,
    private val llm: LlmEnginePort? = null,
    private val remote: RemoteFallbackPort? = null,
) {
    suspend fun execute(input: UserInput): CairnResult {
        val text = input.text.trim()
        if (text.isEmpty()) return CairnResult.Error("Rien à traiter : le texte est vide.")
        return try {
            router.route(text) ?: askLlm(LlmRequest(text))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CairnResult.Error("La commande a échoué : ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    private suspend fun askLlm(request: LlmRequest): CairnResult {
        val reply = llm?.generate(request)?.takeIf { it.isSuccess || remote == null }
            ?: remote?.generate(request)
            ?: return CairnResult.Error("Commande non reconnue, et aucun modèle de langage n'est configuré.")
        return reply.fold(
            onSuccess = { CairnResult.LlmFallback(it) },
            onFailure = { CairnResult.Error("Le modèle de langage n'a pas pu répondre.", it) },
        )
    }
}
