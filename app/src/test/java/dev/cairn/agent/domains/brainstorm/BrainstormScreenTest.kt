package dev.cairn.agent.domains.brainstorm

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.app.CairnApp
import dev.cairn.agent.app.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h900dp")
class BrainstormScreenTest {
    @get:Rule(order = 0) val workManager = object : ExternalResource() {
        override fun before() =
            WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()
    private val session get() = (compose.activity.application as CairnApp).brainstorm

    private fun open() {
        compose.onNodeWithContentDescription("Ajouter").performClick()
        compose.onNodeWithText("Brainstorming").performClick()
    }

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `une séance donne des items visibles dans Tout`() {
        open()
        compose.onNodeWithText("Commencer l'écoute").assertIsDisplayed()

        // Le micro n'existe pas ici : la séance est alimentée comme le ferait le service.
        compose.runOnUiThread {
            session.begin()
            session.onListening()
            session.onSegment("il faut appeler Paul")
            session.onSegment("on pourrait partir en Corse")
            session.onPartial("et puis")
        }
        compose.onNodeWithText("Micro ouvert, même écran éteint").assertIsDisplayed()
        compose.onNodeWithText("2 items repérés · Partir en Corse").assertIsDisplayed()

        compose.runOnUiThread { session.onStopped() }
        compose.onNodeWithContentDescription("Garder : Partir en Corse").performClick()
        compose.onNodeWithText("Appeler Paul").performClick()
        compose.onNode(hasSetTextAction() and hasText("Appeler Paul")).performTextReplacement("Appeler Marie")
        compose.onNodeWithText("Valider").performClick()
        compose.onNodeWithText("Ajouter (1)").performScrollTo().performClick()
        waitForText("1 item ajouté.")

        compose.onNodeWithText("Fermer").performClick()
        compose.onNode(hasText("Tout") and hasClickAction()).performClick()
        waitForText("Appeler Marie")
        compose.onNodeWithText("Partir en Corse").assertDoesNotExist()
    }

    @Test fun `abandonner demande confirmation`() {
        open()
        compose.runOnUiThread {
            session.begin()
            session.onSegment("il faut appeler Paul")
            session.onStopped()
        }
        compose.onNodeWithText("Abandonner").performScrollTo().performClick()
        compose.onNodeWithText("Garder").performClick()
        compose.onNodeWithText("Appeler Paul").assertIsDisplayed()

        compose.onNodeWithText("Abandonner").performScrollTo().performClick()
        compose.onNodeWithText("Abandonner la séance ?").assertIsDisplayed()
        compose.onAllNodesWithText("Abandonner")[1].performClick()
        compose.waitForIdle()
        assertFalse(session.state.value.hasContent)
    }

    @Test fun `parler pendant une séance rouvre la séance`() {
        compose.runOnUiThread {
            session.begin()
            session.onListening()
        }
        compose.onNodeWithContentDescription("Ajouter").performClick()
        compose.onNodeWithText("Parler").performClick()
        compose.onNodeWithText("Micro ouvert, même écran éteint").assertIsDisplayed()
        compose.runOnUiThread { session.onStopped() }
    }
}
