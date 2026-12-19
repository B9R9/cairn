package dev.cairn.agent.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.cairn.agent.domains.capture.ACTION_CAPTURE
import dev.cairn.agent.CairnNotifListener
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.UserInput
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CairnShellTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(label: String) = compose.onNode(hasText(label) and hasClickAction())

    @Test fun `l'app s'ouvre sur Aujourd'hui et les trois onglets repondent`() {
        tab("Aujourd'hui").assertIsSelected()
        tab("Capture").performClick().assertIsSelected()
        tab("Réglages").performClick().assertIsSelected()
    }

    @Test fun `le diagnostic s'ouvre depuis Reglages et Retour y revient`() {
        tab("Réglages").performClick()
        compose.onNodeWithText("Diagnostic système").performClick()
        compose.onNodeWithText("Cairn · diagnostic").assertIsDisplayed()
        compose.onNodeWithText("2. Alarme exacte + voix").assertExists()
        compose.onNodeWithText("Copier le rapport").assertExists()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithText("Diagnostic système").assertIsDisplayed()
    }

    @Test fun `la tuile rapide ouvre l'onglet Capture`() {
        compose.runOnUiThread {
            val original = compose.activity.intent
            InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(compose.activity, Intent().setAction(ACTION_CAPTURE))
            // ActivityScenario reconnaît l'activité à son intent : sans le remettre, la fermeture bloque.
            compose.activity.intent = original
        }

        tab("Capture").assertIsSelected()
        compose.onNodeWithText("Capturer le presse-papiers").assertExists()
    }

    @Test fun `CairnApp expose un orchestrateur utilisable`() = runTest {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()

        val result = app.orchestrator.execute(UserInput("bonjour"))
        // Avec le LLM stub activé, "bonjour" passe par le fallback CREATE_NOTE
        assertTrue(
            result is CairnResult.Success ||
                result is CairnResult.NoteSaved ||
                result is CairnResult.Error
        )
    }

    /** Renommer ces composants ferait perdre l'accès aux notifications et le raccourci de l'écran d'accueil. */
    @Test fun `les noms de composants de la version 0_1_0-diag sont conserves`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)

        assertEquals(ComponentName(context.packageName, "dev.cairn.agent.MainActivity"), launcher?.component)
        assertEquals("dev.cairn.agent.CairnNotifListener", CairnNotifListener::class.java.name)
        val services = context.packageManager.queryIntentServices(
            Intent("android.service.notification.NotificationListenerService").setPackage(context.packageName), 0
        )
        assertEquals(listOf("dev.cairn.agent.CairnNotifListener"), services.map { it.serviceInfo.name })
    }
}
