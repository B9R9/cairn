package dev.cairn.agent.shared.orchestrator

import dev.cairn.agent.shared.llm.contracts.ActionIntent
import dev.cairn.agent.shared.llm.contracts.ActionType
import kotlinx.coroutines.CancellationException

data class UserInput(val text: String)

sealed interface CairnResult {
    /** Commande traitée au Niveau 0. */
    data class Success(val message: String) : CairnResult

    /** Action enregistrée dans `pending_actions`, à valider par l'utilisateur. */
    data class PendingAction(val actionId: Long, val message: String) : CairnResult

    /** Réponse produite par un LLM (Niveau 1 ou 2). */
    data class LlmFallback(val text: String) : CairnResult

    /** Note brute sauvegardée en fallback (échec LLM ou intent inconnu). */
    data class NoteSaved(val path: String) : CairnResult

    data class Error(val message: String, val cause: Throwable? = null) : CairnResult
}

data class LlmRequest(val prompt: String)

/** Niveau 1 : LLM local qui retourne un ActionIntent JSON validé. */
interface LlmEnginePort {
    suspend fun generate(request: LlmRequest): Result<ActionIntent>
}

/** Niveau 2 : LLM distant, optionnel. */
interface RemoteFallbackPort {
    suspend fun generate(request: LlmRequest): Result<ActionIntent>
}

/**
 * Cascade Niveau 0 → 1 → 2.
 * - Niveau 0 : routes déterministes (regex, parsers)
 * - Niveau 1 : LLM local → ActionIntent JSON validé + actions injectées
 * - Niveau 2 : LLM distant (optionnel, tâches différées)
 * - Fallback : CREATE_NOTE avec le texte brut si tout échoue
 */
class WaterfallOrchestrator(
    private val router: DeterministicRouter,
    private val llm: LlmEnginePort? = null,
    private val remote: RemoteFallbackPort? = null,
    private val noteFallback: (suspend (String) -> String?)? = null, // Sauvegarde note brute, retourne le chemin ou null
) {
    suspend fun execute(input: UserInput): CairnResult {
        val text = input.text.trim()
        if (text.isEmpty()) return CairnResult.Error("Rien à traiter : le texte est vide.")
        return try {
            router.route(text) ?: askLlmWithFallback(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CairnResult.Error("La commande a échoué : ${e.message ?: e.javaClass.simpleName}", e)
        }
    }

    private suspend fun askLlmWithFallback(text: String): CairnResult {
        // Niveau 1 : LLM local
        val llmResult = llm?.generate(LlmRequest(text))
        if (llmResult != null && llmResult.isSuccess) {
            val intent = llmResult.getOrNull() ?: return fallbackNote(text)
            return executeIntent(intent, text)
        }

        // Niveau 2 : LLM distant (optionnel)
        val remoteResult = remote?.generate(LlmRequest(text))
        if (remoteResult != null && remoteResult.isSuccess) {
            val intent = remoteResult.getOrNull() ?: return fallbackNote(text)
            return executeIntent(intent, text)
        }

        // Tout a échoué → fallback CREATE_NOTE
        return fallbackNote(text)
    }

    /** Exécute un ActionIntent validé avec ses actions. */
    private suspend fun executeIntent(intent: ActionIntent, rawText: String): CairnResult {
        val params = intent.params
        val messages = mutableListOf<String>()

        for (action in intent.actions) {
            when (action) {
                ActionType.SAVE_NOTE -> {
                    val content = params?.rawText ?: params?.title ?: rawText
                    return fallbackNote(content)
                }
                ActionType.FACILITATE_ROUTE -> {
                    messages.add("Itinéraire vers ${params?.destination}")
                }
                ActionType.CHECK_TRAFFIC -> {
                    messages.add("Vérification trafic vers ${params?.destination}")
                }
                ActionType.CHECK_WEATHER -> {
                    messages.add("Météo pour ${params?.destination ?: params?.datetimeIso}")
                }
                ActionType.DEPARTURE_REMINDER -> {
                    messages.add("Rappel départ à ${params?.datetimeIso}")
                }
                ActionType.CREATE_CALENDAR_EVENT -> {
                    messages.add("Événement : ${params?.title} à ${params?.datetimeIso}")
                }
                ActionType.REMINDER_BEFORE -> {
                    messages.add("Rappel avant ${params?.title}")
                }
                ActionType.ADD_TO_SHOPPING_LIST -> {
                    val items = params?.items?.joinToString(", ") ?: params?.title ?: "article"
                    messages.add("Ajout à la liste : $items")
                }
                ActionType.TAG_NOTE -> {
                    messages.add("Tags : ${params?.tags?.joinToString(", ")}")
                }
                ActionType.UNKNOWN -> Unit
            }
        }

        if (messages.isEmpty()) return fallbackNote(rawText)
        return CairnResult.Success(messages.joinToString(" · "))
    }

    /** Fallback : sauvegarde la note brute via le callback fourni. */
    private suspend fun fallbackNote(text: String): CairnResult {
        val path = noteFallback?.invoke(text)
        return if (path != null) CairnResult.NoteSaved(path)
        else CairnResult.Success("Note : $text")
    }
}
