package dev.cairn.agent.shared.llm.contracts

/** Types d'intent possibles pour une action Cairn. */
enum class IntentType { CREATE_REMINDER, OPEN_ROUTE, CREATE_NOTE, UNKNOWN }

/** Paramètres optionnels d'une action. */
data class ActionParams(
    val title: String? = null,
    val datetimeIso: String? = null,
    val destination: String? = null,
    val rawText: String? = null,
)

/** Contrat de sortie strict du LLM : ActionIntent JSON. */
data class ActionIntent(
    val intent: IntentType,
    val confidence: Float,
    val params: ActionParams? = null,
)
