package dev.cairn.agent.shared.llm.contracts

import java.time.OffsetDateTime
import org.json.JSONObject

/**
 * Validateur déterministe du contrat ActionIntent.
 * Vérifie les champs obligatoires, le parsing ISO de la date,
 * et la confiance minimale selon le niveau.
 */
object ActionIntentValidator {

    /** Seuil de confiance minimum pour le Niveau 1 (routeur). */
    const val MIN_CONFIDENCE_LEVEL1 = 0.8f

    /** Seuil de confiance minimum pour le Niveau 2 (cerveau). */
    const val MIN_CONFIDENCE_LEVEL2 = 0.7f

    sealed interface ValidationResult {
        data class Valid(val intent: ActionIntent) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }

    /**
     * Valide un JSON brute produit par le LLM.
     * Retourne Valid si le contrat est respecté, Invalid sinon.
     */
    fun validate(
        json: String,
        minConfidence: Float = MIN_CONFIDENCE_LEVEL1,
    ): ValidationResult {
        val obj = try {
            JSONObject(extractJson(json))
        } catch (e: Exception) {
            return ValidationResult.Invalid("JSON invalide : ${e.message}")
        }

        // Intent obligatoire
        val intentStr = obj.optString("intent", "")
        val intent = runCatching { IntentType.valueOf(intentStr) }.getOrNull()
            ?: return ValidationResult.Invalid("Intent inconnu ou manquant : '$intentStr'")

        // Confidence obligatoire
        val confidence = obj.optDouble("confidence", -1.0).toFloat()
        if (confidence < 0f || confidence > 1f) {
            return ValidationResult.Invalid("Confidence hors bornes [0,1] : $confidence")
        }
        if (confidence < minConfidence) {
            return ValidationResult.Invalid(
                "Confiance insuffisante : $confidence < $minConfidence"
            )
        }

        // Params optionnels mais validés si présents
        val paramsObj = obj.optJSONObject("params")
        val params = if (paramsObj != null) {
            val title = paramsObj.optString("title").takeIf { it.isNotBlank() }
            val datetimeIso = paramsObj.optString("datetimeIso").takeIf { it.isNotBlank() }
            val destination = paramsObj.optString("destination").takeIf { it.isNotBlank() }
            val rawText = paramsObj.optString("rawText").takeIf { it.isNotBlank() }

            // Si datetimeIso présent, doit être un ISO valide
            if (datetimeIso != null) {
                try {
                    OffsetDateTime.parse(datetimeIso)
                } catch (e: Exception) {
                    return ValidationResult.Invalid("datetimeIso invalide : '$datetimeIso'")
                }
            }

            // Au moins un champ doit être renseigné si params présent
            if (title == null && datetimeIso == null && destination == null && rawText == null) {
                return ValidationResult.Invalid("params vide : au moins un champ requis")
            }

            ActionParams(title, datetimeIso, destination, rawText)
        } else {
            null
        }

        // CREATE_NOTE nécessite rawText ou title
        if (intent == IntentType.CREATE_NOTE && params?.rawText == null && params?.title == null) {
            return ValidationResult.Invalid("CREATE_NOTE nécessite rawText ou title")
        }

        // OPEN_ROUTE nécessite destination
        if (intent == IntentType.OPEN_ROUTE && params?.destination == null) {
            return ValidationResult.Invalid("OPEN_ROUTE nécessite destination")
        }

        // CREATE_REMINDER nécessite title ou datetimeIso
        if (intent == IntentType.CREATE_REMINDER && params?.title == null && params?.datetimeIso == null) {
            return ValidationResult.Invalid("CREATE_REMINDER nécessite title ou datetimeIso")
        }

        return ValidationResult.Valid(ActionIntent(intent, confidence, params))
    }

    /** Extrait le JSON même si le LLM ajoute des balises \`\`\`json ou du texte parasite. */
    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        // Retire les balises ```json ... ```
        val fenceMatch = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(trimmed)
        if (fenceMatch != null) return fenceMatch.groupValues[1].trim()
        // Cherche le premier { et le dernier }
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) return trimmed.substring(start, end + 1)
        return trimmed
    }
}
