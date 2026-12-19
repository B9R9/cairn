package dev.cairn.agent.shared.llm.contracts

/**
 * Policy déterministe : mappe une catégorie de note vers les actions à exécuter.
 * Sépare la classification (LLM) de l'expansion d'actions (Kotlin).
 */
object ActionPolicy {

    /**
     * Retourne la liste des actions par défaut pour une catégorie et ses params.
     * Les actions nécessitent des params spécifiques pour être exécutable.
     */
    fun actionsFor(category: NoteCategory, params: RawActionParams?): List<ActionType> = when (category) {
        NoteCategory.VOYAGE -> buildList {
            if (params?.destination != null) add(ActionType.FACILITATE_ROUTE)
            if (params?.datetimeIso != null) {
                add(ActionType.CHECK_WEATHER)
                add(ActionType.DEPARTURE_REMINDER)
            }
            if (params?.destination != null && params.datetimeIso != null) {
                add(ActionType.CHECK_TRAFFIC)
            }
            if (isEmpty()) add(ActionType.SAVE_NOTE)
        }

        NoteCategory.RENDEZ_VOUS -> buildList {
            if (params?.datetimeIso != null || params?.title != null) {
                add(ActionType.CREATE_CALENDAR_EVENT)
                add(ActionType.REMINDER_BEFORE)
            }
            if (isEmpty()) add(ActionType.SAVE_NOTE)
        }

        NoteCategory.ACHAT -> buildList {
            if (params?.items != null && params.items.isNotEmpty()) {
                add(ActionType.ADD_TO_SHOPPING_LIST)
            } else if (params?.title != null) {
                add(ActionType.ADD_TO_SHOPPING_LIST)
            }
            if (isEmpty()) add(ActionType.SAVE_NOTE)
        }

        NoteCategory.MEMO -> listOf(ActionType.SAVE_NOTE, ActionType.TAG_NOTE)

        NoteCategory.AUTRE -> listOf(ActionType.SAVE_NOTE)
    }

    /**
     * Valide qu'une action est exécutable avec les params fournis.
     * Retourne false si les params requis manquent.
     */
    fun isActionExecutable(action: ActionType, params: ActionParams?): Boolean = when (action) {
        ActionType.FACILITATE_ROUTE -> params?.destination != null
        ActionType.CHECK_TRAFFIC -> params?.destination != null && params.datetimeIso != null
        ActionType.CHECK_WEATHER -> params?.destination != null || params?.datetimeIso != null
        ActionType.DEPARTURE_REMINDER -> params?.datetimeIso != null
        ActionType.CREATE_CALENDAR_EVENT -> params?.title != null && params?.datetimeIso != null
        ActionType.REMINDER_BEFORE -> params?.datetimeIso != null
        ActionType.SAVE_NOTE -> params?.rawText != null || params?.title != null
        ActionType.TAG_NOTE -> params?.tags != null && params.tags.isNotEmpty()
        ActionType.ADD_TO_SHOPPING_LIST -> params?.items != null && params.items.isNotEmpty() || params?.title != null
        ActionType.UNKNOWN -> false
    }

    /** Filtre les actions non exécutables avec les params fournis. */
    fun filterExecutable(actions: List<ActionType>, params: ActionParams?): List<ActionType> =
        actions.filter { isActionExecutable(it, params) }
}
