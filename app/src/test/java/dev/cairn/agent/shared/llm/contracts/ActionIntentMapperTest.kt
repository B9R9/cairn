package dev.cairn.agent.shared.llm.contracts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActionIntentMapperTest {

    @Test fun `map VOYAGE avec destination et date injecte les actions voyage`() {
        val dto = LlmClassificationDto(
            category = NoteCategory.VOYAGE,
            confidence = 0.9f,
            params = RawActionParams(destination = "Porvoo", datetimeIso = "2026-12-20T09:00:00+01:00"),
        )
        val result = ActionIntentMapper.map(dto)
        assertTrue(result is ActionIntentMapper.MappingResult.Success)
        val intent = (result as ActionIntentMapper.MappingResult.Success).intent
        assertEquals(NoteCategory.VOYAGE, intent.category)
        assertTrue(intent.actions.contains(ActionType.FACILITATE_ROUTE))
        assertTrue(intent.actions.contains(ActionType.DEPARTURE_REMINDER))
    }

    @Test fun `map RENDEZ_VOUS avec date injecte CREATE_CALENDAR_EVENT`() {
        val dto = LlmClassificationDto(
            category = NoteCategory.RENDEZ_VOUS,
            confidence = 0.85f,
            params = RawActionParams(title = "Dentiste", datetimeIso = "2026-12-20T14:30:00+01:00"),
        )
        val result = ActionIntentMapper.map(dto)
        assertTrue(result is ActionIntentMapper.MappingResult.Success)
        val intent = (result as ActionIntentMapper.MappingResult.Success).intent
        assertTrue(intent.actions.contains(ActionType.CREATE_CALENDAR_EVENT))
    }

    @Test fun `map avec confiance trop basse est rejete`() {
        val dto = LlmClassificationDto(
            category = NoteCategory.MEMO,
            confidence = 0.3f,
        )
        val result = ActionIntentMapper.map(dto)
        assertTrue(result is ActionIntentMapper.MappingResult.Failure)
    }

    @Test fun `map avec datetimeIso invalide est rejete`() {
        val dto = LlmClassificationDto(
            category = NoteCategory.RENDEZ_VOUS,
            confidence = 0.9f,
            params = RawActionParams(datetimeIso = "pas-une-date"),
        )
        val result = ActionIntentMapper.map(dto)
        assertTrue(result is ActionIntentMapper.MappingResult.Failure)
    }

    @Test fun `map sans actions executables fallback SAVE_NOTE`() {
        val dto = LlmClassificationDto(
            category = NoteCategory.VOYAGE,
            confidence = 0.9f,
            params = RawActionParams(), // vide
        )
        val result = ActionIntentMapper.map(dto)
        assertTrue(result is ActionIntentMapper.MappingResult.Success)
        val intent = (result as ActionIntentMapper.MappingResult.Success).intent
        assertEquals(listOf(ActionType.SAVE_NOTE), intent.actions)
    }
}
