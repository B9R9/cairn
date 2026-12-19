package dev.cairn.agent.shared.llm.contracts

import org.json.JSONArray
import org.json.JSONObject

/**
 * Validateur déterministe du contrat LlmClassificationDto (sortie brute du LLM).
 * Vérifie les champs obligatoires, le parsing ISO de la date,
 * et la confiance minimale.
 */
object LlmClassificationValidator {

    /** Seuil de confiance minimum pour le Niveau 1 (routeur). */
    const val MIN_CONFIDENCE_LEVEL1 = 0.5f

    sealed interface ValidationResult {
        data class Valid(val dto: LlmClassificationDto) : ValidationResult
        data class Invalid(val reason: String) : ValidationResult
    }

    /**
     * Valide un JSON brute produit par le LLM Niveau 1.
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

        // Category obligatoire
        val categoryStr = obj.optString("category", "")
        val category = runCatching { NoteCategory.valueOf(categoryStr) }.getOrNull()
            ?: return ValidationResult.Invalid("Category inconnue ou manquante : '$categoryStr'")

        // Confidence obligatoire
        val confidence = obj.optDouble("confidence", -1.0).toFloat()
        if (confidence < 0f || confidence > 1f) {
            return ValidationResult.Invalid("Confidence hors bornes [0,1] : $confidence")
        }
        if (confidence < minConfidence) {
            return ValidationResult.Invalid("Confiance insuffisante : $confidence < $minConfidence")
        }

        // Params optionnels mais validés si présents
        val paramsObj = obj.optJSONObject("params")
        val params = if (paramsObj != null) {
            val title = paramsObj.optString("title").takeIf { it.isNotBlank() }
            val datetimeIso = paramsObj.optString("datetimeIso").takeIf { it.isNotBlank() }
            val destination = paramsObj.optString("destination").takeIf { it.isNotBlank() }

            // items : liste optionnelle
            val items = paramsObj.optJSONArray("items")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            }

            // tags : liste optionnelle
            val tags = paramsObj.optJSONArray("tags")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            }

            // Si datetimeIso présent, doit être un ISO valide
            if (datetimeIso != null) {
                try {
                    java.time.OffsetDateTime.parse(datetimeIso)
                } catch (e: Exception) {
                    return ValidationResult.Invalid("datetimeIso invalide : '$datetimeIso'")
                }
            }

            RawActionParams(title, datetimeIso, destination, items, tags)
        } else {
            null
        }

        return ValidationResult.Valid(LlmClassificationDto(category, confidence, params))
    }

    /** Extrait le JSON même si le LLM ajoute des balises ```json ou du texte parasite. */
    private fun extractJson(raw: String): String {
        val trimmed = raw.trim()
        val fenceMatch = Regex("```(?:json)?\\s*([\\s\\S]*?)```").find(trimmed)
        if (fenceMatch != null) return fenceMatch.groupValues[1].trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) return trimmed.substring(start, end + 1)
        return trimmed
    }
}
