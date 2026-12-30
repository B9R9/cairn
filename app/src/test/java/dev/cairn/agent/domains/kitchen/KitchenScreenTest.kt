package dev.cairn.agent.domains.kitchen

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.app.CairnApp
import dev.cairn.agent.app.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun openCoursy() {
        tap("Apps")
        tap("Coursy")
    }

    private fun send(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.onNodeWithContentDescription("Envoyer").performClick()
    }

    @Test fun `du repas a la liste, au placard, puis au vote`() {
        openCoursy()
        send("Quiche : 4 œufs, 20 cl de crème")
        compose.onNodeWithText("Quiche est au menu", substring = true).assertIsDisplayed()

        tap("Liste")
        compose.onNodeWithText("20 cl").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pris : Œufs").performClick()
        tap("Envoyer en note")
        val shared = shadowOf(compose.activity).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertEquals("Crème, 20 cl", shared?.getStringExtra(Intent.EXTRA_TEXT))
        tap("Ranger 1 article")

        tap("Placard")
        compose.onNodeWithText("Œufs").assertIsDisplayed()

        tap("Semaine")
        compose.onNodeWithText("Quiche").performClick()
        compose.onNodeWithText("Étapes").assertIsDisplayed()
        tap("On l'a mangé")
        compose.onNodeWithContentDescription("Quiche : 5 étoiles").performClick()
        compose.onNodeWithText("Quiche : 5 sur 5.").assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Repas déjà mangés · 1"))
    }

    @Test fun `un ticket lu se corrige avant d'entrer au placard`() {
        openCoursy()
        tap("Placard")
        compose.onNodeWithText("Photographier le ticket").assertIsDisplayed()
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        compose.runOnUiThread { app.kitchen.readReceipt(listOf("KEVYTMAITO 1L 1,05", "OUTO TUOTE 2,00")) }
        compose.onNodeWithText("OUTO TUOTE · pas reconnu").assertIsDisplayed()
        compose.onNodeWithContentDescription("Nom : OUTO TUOTE").performTextReplacement("Bougies")
        tap("Mettre au placard")
        compose.onNodeWithText("Bougies").assertIsDisplayed()
        compose.onNodeWithText("1 l").assertIsDisplayed()
    }

    @Test fun `une note de courses part dans la liste`() {
        tap("Aujourd'hui")
        compose.onNodeWithContentDescription("Ajouter").performClick()
        tap("Écrire")
        compose.onNode(hasSetTextAction() and hasText("Description courte")).performTextInput("Il faut du lait et 6 œufs")
        tap("Coursy, courses : Lait, Œufs 6")
        tap("Enregistrer")
        waitForText("Apps")
        openCoursy()
        tap("Liste")
        compose.onNodeWithContentDescription("Pris : Lait").assertIsDisplayed()
        compose.onNodeWithContentDescription("Pris : Œufs").assertIsDisplayed()
    }

    @Test fun `un repas note sans recette se complete dans Coursy`() {
        tap("Aujourd'hui")
        compose.onNodeWithContentDescription("Ajouter").performClick()
        tap("Écrire")
        compose.onNode(hasSetTextAction() and hasText("Description courte")).performTextInput("Lasagnes demain")
        tap("Coursy, repas : Dîner : Lasagnes, ingrédients à compléter dans Coursy")
        tap("Enregistrer")
        waitForText("Apps")
        openCoursy()
        compose.onNodeWithText("Dîner · ingrédients à compléter").assertIsDisplayed()
        compose.onNodeWithText("Lasagnes").performClick()
        compose.onNodeWithText("Demain").assertIsDisplayed()
        compose.onNode(hasSetTextAction() and hasText("Ingrédients")).performTextInput("500 g pâtes")
        tap("Ajouter à la liste")
        compose.onNodeWithText("500 g").assertIsDisplayed()
    }

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    /** Aucun accès à Internet : c'est ce qui garantit que tickets et photos ne partent pas. */
    @Test fun `l'app ne demande pas Internet`() {
        val info = compose.activity.packageManager.getPackageInfo(compose.activity.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(Manifest.permission.INTERNET in info.requestedPermissions.orEmpty())
    }

    @Test fun `une carte glissee a droite va dans la semaine, a gauche non`() {
        openCoursy()
        tap("Idées")
        tap("Déjeuners")
        tap("Proposer des idées")
        compose.onNodeWithText("Encore 10 idées").assertIsDisplayed()
        tap("Non")
        waitForText("Encore 9 idées")
        compose.onNodeWithText("Voir la recette").performTouchInput { swipeRight() }
        waitForText("1 plat choisi")
        compose.onNodeWithText("Encore 8 idées").assertIsDisplayed()
        compose.onNodeWithText("Mettre dans la semaine", substring = true).performClick()
        compose.onNodeWithText("Repas prévus · 1").assertIsDisplayed()

        tap("Liste")
        tap("Panier Prisma")
        compose.onNodeWithText("Ou article par article", substring = true).assertIsDisplayed()
    }

    @Test fun `une place vide se remplit depuis le livre`() {
        openCoursy()
        compose.onNodeWithContentDescription("Choisir un plat, demain, dîner").performClick()
        compose.onNodeWithText("Pour demain, dîner").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextInput("minestrone")
        waitForText("Recettes pour vous · 1")
        tap("Minestrone")
        tap("Choisir ce plat")
        compose.onNodeWithText("Repas prévus · 1").assertIsDisplayed()
        compose.onNodeWithText("Minestrone").performClick()
        compose.onNodeWithText("Demain").assertIsDisplayed()
        compose.onNodeWithText("Modifier les étapes").assertIsDisplayed()
    }

    @Test fun `une recette cherchee dans le livre arrive au menu avec ses etapes`() {
        openCoursy()
        tap("Recettes")
        compose.onNode(hasSetTextAction()).performTextInput("minestrone")
        waitForText("Minestrone")
        tap("Minestrone")
        compose.onNodeWithText("Préparation").assertIsDisplayed()
        tap("Ajouter au menu")
        tap("Semaine")
        compose.onNodeWithText("Repas prévus · 1").assertIsDisplayed()
    }

    @Test fun `le placard mene aux recettes possibles`() {
        openCoursy()
        tap("Placard")
        send("œufs, lait, farine, beurre, fromage râpé, jambon, pâtes, crème")
        tap("Que cuisiner avec ça ?")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("tout est à la maison", substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun `la sauvegarde se trouve dans le foyer`() {
        openCoursy()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Le foyer"))
        tap("Le foyer")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Sauvegarde"))
        compose.onNodeWithText("Sauvegarder").performScrollTo().performClick()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, shadowOf(compose.activity).nextStartedActivity.action)
    }

    @Test fun `une allergie est signalee dans la liste`() {
        openCoursy()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Le foyer"))
        tap("Le foyer")
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Allergies"))
        compose.onNodeWithText("Lait").performScrollTo().performClick()
        tap("Liste")
        send("beurre")
        compose.onNodeWithText("Allergie, contient : lait").assertIsDisplayed()
    }
}
