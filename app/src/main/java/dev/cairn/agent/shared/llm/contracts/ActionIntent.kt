package dev.cairn.agent.shared.llm.contracts

/** Catégories de notes reconnues par le LLM routeur. */
enum class NoteCategory { VOYAGE, RENDEZ_VOUS, MEMO, ACHAT, AUTRE }

/** Types d'actions que Cairn peut exécuter. */
enum class ActionType {
    // Voyage
    FACILITATE_ROUTE, CHECK_TRAFFIC, CHECK_WEATHER, DEPARTURE_REMINDER,
    // Rendez-vous
    CREATE_CALENDAR_EVENT, REMINDER_BEFORE,
    // Memo
    SAVE_NOTE, TAG_NOTE,
    // Achat
    ADD_TO_SHOPPING_LIST,
    UNKNOWN
}

/** Paramètres bruts retournés par le LLM (plats, tous nullable). */
data class RawActionParams(
    val title: String? = null,
    val datetimeIso: String? = null,
    val destination: String? = null,
    val items: List<String>? = null,
    val tags: List<String>? = null,
)

/** Sortie brute du LLM Niveau 1 — petite, rapide, facile à contraindre. */
data class LlmClassificationDto(
    val category: NoteCategory,
    val confidence: Float,
    val params: RawActionParams? = null,
)

/** Params typés pour l'exécution des actions. */
data class ActionParams(
    val title: String? = null,
    val datetimeIso: String? = null,
    val destination: String? = null,
    val items: List<String>? = null,
    val tags: List<String>? = null,
    val rawText: String? = null,
)

/** Intent final avec actions injectées par la policy déterministe. */
data class ActionIntent(
    val category: NoteCategory,
    val confidence: Float,
    val actions: List<ActionType>,
    val params: ActionParams? = null,
)
