package dev.cairn.agent.shared.llm.contracts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActionIntentValidatorTest {

    @Test fun `JSON nominal CREATE_NOTE est valide`() {
        val json = """{"intent":"CREATE_NOTE","confidence":0.95,"params":{"rawText":"acheter du pain"}}"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Valid)
        val valid = result as ActionIntentValidator.ValidationResult.Valid
        assertEquals(IntentType.CREATE_NOTE, valid.intent.intent)
        assertEquals(0.95f, valid.intent.confidence, 0.001f)
        assertEquals("acheter du pain", valid.intent.params?.rawText)
    }

    @Test fun `JSON avec balises json est extrait correctement`() {
        val json = """```json
{"intent":"OPEN_ROUTE","confidence":0.9,"params":{"destination":"Porvoo"}}
```"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Valid)
    }

    @Test fun `JSON avec texte parasite est extrait`() {
        val json = """Voici la réponse :
{"intent":"CREATE_REMINDER","confidence":0.85,"params":{"title":"RDV","datetimeIso":"2026-12-20T14:30:00+01:00"}}
Fin."""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Valid)
    }

    @Test fun `intent inconnu est rejete`() {
        val json = """{"intent":"DELETE_ALL","confidence":0.9}"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }

    @Test fun `confidence trop basse est rejetee`() {
        val json = """{"intent":"CREATE_NOTE","confidence":0.5,"params":{"rawText":"test"}}"""
        val result = ActionIntentValidator.validate(json, minConfidence = 0.8f)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }

    @Test fun `datetimeIso invalide est rejete`() {
        val json = """{"intent":"CREATE_REMINDER","confidence":0.9,"params":{"datetimeIso":"pas-une-date"}}"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }

    @Test fun `OPEN_ROUTE sans destination est rejete`() {
        val json = """{"intent":"OPEN_ROUTE","confidence":0.9,"params":{}}"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }

    @Test fun `CREATE_NOTE sans rawText ni title est rejete`() {
        val json = """{"intent":"CREATE_NOTE","confidence":0.9,"params":{}}"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }

    @Test fun `params vide est rejete`() {
        val json = """{"intent":"CREATE_REMINDER","confidence":0.9,"params":{}}"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }

    @Test fun `JSON tronque est rejete`() {
        val json = """{"intent":"CREATE_NOTE","confidence":0.9"""
        val result = ActionIntentValidator.validate(json)
        assertTrue(result is ActionIntentValidator.ValidationResult.Invalid)
    }
}
