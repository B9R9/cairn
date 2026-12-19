package dev.cairn.agent.shared.llm.contracts

import java.time.OffsetDateTime

/**
 * Mapping déterministe : LlmClassificationDto → ActionIntent.
 * Injecte les actions via ActionPolicy et valide les params requis.
 */
object ActionIntentMapper {

    sealed interface MappingResult {
        data class Success(val intent: ActionIntent) : MappingResult
        data class Failure(val reason: String) : MappingResult
    }

    /**
     * Convertit un LlmClassificationDto en ActionIntent avec actions injectées.
     * Valide que les params requis pour chaque action sont présents.
     */
    fun map(dto: LlmClassificationDto, rawText: String? = null): MappingResult {
        // Vérifie la confiance minimale
        if (dto.confidence < 0.5f) {
            return MappingResult.Failure("Confiance trop basse : ${dto.confidence}")
        }

        val params = dto.params
        val actionParams = ActionParams(
            title = params?.title,
            datetimeIso = params?.datetimeIso,
            destination = params?.destination,
            items = params?.items,
            tags = params?.tags,
            rawText = rawText,
        )

        // Valide datetimeIso si présent
        if (actionParams.datetimeIso != null) {
            try {
                OffsetDateTime.parse(actionParams.datetimeIso)
            } catch (e: Exception) {
                return MappingResult.Failure("datetimeIso invalide : '${actionParams.datetimeIso}'")
            }
        }

        // Injecte les actions via la policy
        val actions = ActionPolicy.actionsFor(dto.category, params)
        val executableActions = ActionPolicy.filterExecutable(actions, actionParams)

        if (executableActions.isEmpty()) {
            // Aucune action exécutable → fallback SAVE_NOTE
            return MappingResult.Success(
                ActionIntent(
                    category = dto.category,
                    confidence = dto.confidence,
                    actions = listOf(ActionType.SAVE_NOTE),
                    params = actionParams,
                )
            )
        }

        return MappingResult.Success(
            ActionIntent(
                category = dto.category,
                confidence = dto.confidence,
                actions = executableActions,
                params = actionParams,
            )
        )
    }
}
