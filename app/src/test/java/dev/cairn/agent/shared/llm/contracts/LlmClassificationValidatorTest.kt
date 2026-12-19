package dev.cairn.agent.shared.llm.contracts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LlmClassificationValidatorTest {

    @Test fun `JSON nominal VOYAGE est valide`() {
        val json = """{
            "category": "VOYAGE",
            "confidence": 0.9,
            "params": {"destination": "Porvoo", "datetimeIso": "2026-12-20T09:00:00+01:00"}
        }"""
        val result = LlmClassificationValidator.validate(json)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Valid)
        val valid = result as LlmClassificationValidator.ValidationResult.Valid
        assertEquals(NoteCategory.VOYAGE, valid.dto.category)
        assertEquals("Porvoo", valid.dto.params?.destination)
    }

    @Test fun `JSON avec balises json est extrait`() {
        val json = """```json
{"category":"ACHAT","confidence":0.85,"params":{"items":["pain","lait"]}}
```"""
        val result = LlmClassificationValidator.validate(json)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Valid)
    }

    @Test fun `category inconnue est rejetee`() {
        val json = """{"category":"INCONNU","confidence":0.9}"""
        val result = LlmClassificationValidator.validate(json)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Invalid)
    }

    @Test fun `confidence trop basse est rejetee`() {
        val json = """{"category":"MEMO","confidence":0.3}"""
        val result = LlmClassificationValidator.validate(json, minConfidence = 0.5f)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Invalid)
    }

    @Test fun `datetimeIso invalide est rejete`() {
        val json = """{"category":"RENDEZ_VOUS","confidence":0.9,"params":{"datetimeIso":"pas-une-date"}}"""
        val result = LlmClassificationValidator.validate(json)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Invalid)
    }

    @Test fun `JSON tronque est rejete`() {
        val json = """{"category":"MEMO","confidence":0.9"""
        val result = LlmClassificationValidator.validate(json)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Invalid)
    }

    @Test fun `params avec items liste est parse`() {
        val json = """{"category":"ACHAT","confidence":0.9,"params":{"items":["pain","lait"]}}"""
        val result = LlmClassificationValidator.validate(json)
        assertTrue(result is LlmClassificationValidator.ValidationResult.Valid)
        val valid = result as LlmClassificationValidator.ValidationResult.Valid
        assertEquals(listOf("pain", "lait"), valid.dto.params?.items)
    }
}
