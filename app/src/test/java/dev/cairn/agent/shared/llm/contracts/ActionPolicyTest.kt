package dev.cairn.agent.shared.llm.contracts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ActionPolicyTest {

    @Test fun `VOYAGE avec destination et date produit les actions voyage`() {
        val params = RawActionParams(destination = "Porvoo", datetimeIso = "2026-12-20T09:00:00+01:00")
        val actions = ActionPolicy.actionsFor(NoteCategory.VOYAGE, params)
        assertTrue(actions.contains(ActionType.FACILITATE_ROUTE))
        assertTrue(actions.contains(ActionType.CHECK_WEATHER))
        assertTrue(actions.contains(ActionType.DEPARTURE_REMINDER))
        assertTrue(actions.contains(ActionType.CHECK_TRAFFIC))
    }

    @Test fun `VOYAGE sans destination fallback SAVE_NOTE`() {
        val actions = ActionPolicy.actionsFor(NoteCategory.VOYAGE, null)
        assertEquals(listOf(ActionType.SAVE_NOTE), actions)
    }

    @Test fun `RENDEZ_VOUS avec date produit CREATE_CALENDAR_EVENT et REMINDER_BEFORE`() {
        val params = RawActionParams(title = "Dentiste", datetimeIso = "2026-12-20T14:30:00+01:00")
        val actions = ActionPolicy.actionsFor(NoteCategory.RENDEZ_VOUS, params)
        assertTrue(actions.contains(ActionType.CREATE_CALENDAR_EVENT))
        assertTrue(actions.contains(ActionType.REMINDER_BEFORE))
    }

    @Test fun `ACHAT avec items produit ADD_TO_SHOPPING_LIST`() {
        val params = RawActionParams(items = listOf("pain", "lait"))
        val actions = ActionPolicy.actionsFor(NoteCategory.ACHAT, params)
        assertEquals(listOf(ActionType.ADD_TO_SHOPPING_LIST), actions)
    }

    @Test fun `MEMO produit SAVE_NOTE et TAG_NOTE`() {
        val actions = ActionPolicy.actionsFor(NoteCategory.MEMO, null)
        assertEquals(listOf(ActionType.SAVE_NOTE, ActionType.TAG_NOTE), actions)
    }

    @Test fun `isActionExecutable vérifie les params requis`() {
        val params = ActionParams(destination = "Porvoo")
        assertTrue(ActionPolicy.isActionExecutable(ActionType.FACILITATE_ROUTE, params))
        assertFalse(ActionPolicy.isActionExecutable(ActionType.CREATE_CALENDAR_EVENT, params))
    }

    @Test fun `filterExecutable filtre les actions non exécutables`() {
        val params = ActionParams(destination = "Porvoo") // pas de datetimeIso
        val actions = listOf(ActionType.FACILITATE_ROUTE, ActionType.DEPARTURE_REMINDER)
        val filtered = ActionPolicy.filterExecutable(actions, params)
        assertEquals(listOf(ActionType.FACILITATE_ROUTE), filtered)
    }
}
