package dev.cairn.agent.domains.kitchen

import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h1600dp")
class KitchenScreenTest {
    @get:Rule(order = 0) val workManager = object : ExternalResource() {
        override fun before() =
            WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private fun tap(label: String) = compose.onNode(hasText(label) and hasClickAction()).performClick()

    private fun send(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.onNodeWithContentDescription("Envoyer").performClick()
    }

    @Test fun `du repas a la liste, au placard, puis au vote`() {
        tap("Coursy")
        send("Quiche : 4 œufs, 20 cl de crème")
        compose.onNodeWithText("Quiche est au menu, la liste est à jour.").assertIsDisplayed()

        tap("Liste")
        compose.onNodeWithText("20 cl").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pris : Œufs").performClick()
        tap("Envoyer en note")
        val shared = shadowOf(compose.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals("Crème, 20 cl", shared?.getStringExtra(Intent.EXTRA_TEXT))
        tap("Ranger 1 article")

        tap("Placard")
        compose.onNodeWithText("Œufs").assertIsDisplayed()

        tap("Repas")
        tap("Quiche")
        tap("On l'a mangé")
        compose.onNodeWithContentDescription("Quiche : 5 étoiles").performClick()
        compose.onNodeWithText("Quiche : 5 sur 5.").assertIsDisplayed()
        compose.onNodeWithText("Repas déjà mangés · 1").assertIsDisplayed()
    }

    @Test fun `des idees cochees deviennent des repas`() {
        tap("Coursy")
        tap("Midis")
        tap("Proposer des idées")
        compose.onNodeWithContentDescription("Choisir : Salade de pâtes au thon").performClick()
        compose.onNodeWithText("Ajouter 1 repas", substring = true).assertIsEnabled().performClick()
        compose.onNodeWithText("Repas prévus · 1").assertIsDisplayed()

        tap("Liste")
        tap("Panier Prisma")
        compose.onNodeWithText("tonnikala").assertIsDisplayed()
    }
}
