package dev.cairn.agent.app

import android.app.AlarmManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.domains.apps.MiniApp
import java.time.LocalDate
import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.capture.ACTION_CAPTURE
import dev.cairn.agent.domains.departure.VoiceReminderReceiver
import dev.cairn.agent.domains.modules.module
import dev.cairn.agent.shared.orchestrator.CairnResult
import dev.cairn.agent.shared.orchestrator.UserInput
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.LookStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
class CairnShellTest {
    /** Avant [compose] : l'activité planifie ses tâches dès son ouverture. */
    @get:Rule(order = 0) val workManager = object : ExternalResource() {
        override fun before() =
            WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private fun tab(label: String) = compose.onNode(hasText(label) and hasClickAction())

    @Test fun `l'app s'ouvre sur le chat et les quatre onglets repondent`() {
        tab("Cairn").assertIsSelected()
        tab("Aujourd'hui").performClick().assertIsSelected()
        tab("Apps").performClick().assertIsSelected()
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

    @Test fun `l'essai du modele s'ouvre depuis Reglages et propose de l'importer`() {
        tab("Réglages").performClick()
        compose.onNodeWithText("Modèle local").performScrollTo().performClick()
        compose.onNodeWithText("Choisir le fichier").performScrollTo().assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }

        compose.onNodeWithText("Diagnostic système").assertIsDisplayed()
    }

    @Test fun `le theme se change dans Reglages et reste choisi`() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        assertEquals(Look.DAWN, app.looks.look.value)
        tab("Réglages").performClick()
        compose.onNodeWithText("Apparence").performScrollTo().performClick()
        compose.onNode(hasText("Galets") and hasClickAction()).performScrollTo().performClick().assertIsSelected()

        assertEquals(Look.PEBBLES, LookStore(app).look.value)
        for (label in listOf("Cairn", "Aujourd'hui", "Apps")) tab(label).performClick().assertIsSelected()
    }

    private fun openApp(label: String) {
        tab("Apps").performClick()
        // Sur le petit écran des tests, la dernière app est sous le bas de l'écran.
        compose.onNode(hasText(label) and hasClickAction()).performScrollTo().performClick()
    }

    @Test fun `chaque app s'ouvre seule et Retour revient a la liste`() {
        for (label in listOf("Notes", "Agenda", "Coursy", "Maison", "Notifications")) {
            openApp(label)
            compose.waitUntil(5_000) {
                compose.onAllNodesWithContentDescription("Toutes les apps").fetchSemanticsNodes().isNotEmpty()
            }
            if (label == "Agenda") {
                compose.onNodeWithText("Liste").assertIsSelected()
                compose.onNodeWithText("Mois").performClick()
                compose.onNodeWithContentDescription("Mois suivant").assertIsDisplayed()
            }
            compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
            waitForText("Tes notes et tes actions, avec la recherche Obsidian")
        }
    }

    private fun say(text: String) {
        compose.onNodeWithContentDescription("Message à Cairn").performTextInput(text)
        compose.onNodeWithContentDescription("Envoyer").performClick()
    }

    @Test fun `le chat propose une action, qui arrive dans Notes une fois ajoutee`() {
        say("il faut appeler Paul demain")
        waitForText("Notes · Action")
        compose.onNodeWithText("Appeler Paul").assertExists()

        compose.onNodeWithText("Ajouter").performClick()
        waitForText("Ouvrir Notes")
        compose.onNodeWithText("Ouvrir Notes").performClick()

        waitForText("Appeler Paul")
        compose.onNodeWithText("À venir", substring = true).assertExists()
    }

    @Test fun `le chat envoie les courses a Coursy`() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        say("il faut du lait et des œufs")
        waitForText("Coursy · Courses")
        assertTrue(app.kitchen.state.value.extras.isEmpty())

        compose.onNodeWithText("Ajouter").performClick()

        waitForText("Ouvrir Coursy")
        assertEquals(2, app.kitchen.state.value.extras.size)
    }

    @Test fun `la maison obeit au chat et a son ecran`() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        fun on(id: String) = app.home.devices.value.first { it.id == id }.on
        say("allume le plafonnier du salon")
        waitForText("C'est fait dans la maison de démonstration :\n• Salon, plafonnier : marche")
        assertTrue(on("salon-plafonnier"))

        openApp("Maison")
        waitForText("Tout éteindre")
        compose.onNodeWithContentDescription("Plafonnier, Salon").performClick()
        assertTrue(!on("salon-plafonnier"))
        assertTrue(on("salon-lecture"))
        compose.onNodeWithText("Tout éteindre").performClick()
        assertTrue(!on("salon-lecture"))
    }

    @Test fun `une app du catalogue s'active, recoit une phrase du chat et se modifie`() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        tab("Apps").performClick()
        compose.onNodeWithText("Ajouter des apps").performScrollTo().performClick()
        compose.onNodeWithText("Papiers et entretien").performClick()
        assertTrue(MiniApp.PAPERS in app.modules.state.value.apps)

        tab("Cairn").performClick()
        say("La voiture passe au contrôle le 3 mai")
        waitForText("Papiers et entretien · Entretien d'un véhicule")
        assertTrue(app.modules.state.value.cards.isEmpty())
        compose.onNodeWithText("Ajouter").performClick()
        waitForText("Ouvrir Papiers et entretien")
        compose.onNodeWithText("Ouvrir Papiers et entretien").performClick()

        waitForText("Contrôle technique")
        compose.onNodeWithText("Contrôle technique").performClick()
        compose.onNodeWithText("Modifier").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Contrôle technique")).performTextReplacement("Vidange")
        compose.onNodeWithText("Enregistrer").performScrollTo().performClick()
        waitForText("Supprimer")
        assertEquals(listOf("Vidange"), app.modules.state.value.cards.map { it.title })

        compose.onNodeWithText("Supprimer").performScrollTo().performClick()
        waitForText("Annuler")
        assertTrue(app.modules.state.value.cards.isEmpty())
        compose.onNodeWithText("Annuler").performClick()
        assertEquals(1, app.modules.state.value.cards.size)
    }

    @Test fun `chaque app du catalogue s'ouvre, vide, avec son exemple`() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        compose.runOnUiThread { MiniApp.CATALOGUE.forEach { app.modules.enable(it, true) } }
        for (entry in MiniApp.CATALOGUE) {
            openApp(entry.label)
            waitForText("Rien ici pour l'instant. Écris en bas ou dis-le au chat, par exemple « ${entry.module!!.hint} ».")
        }
    }

    @Test fun `le centre de notifications montre un rappel et coupe une app`() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        compose.runOnUiThread {
            app.modules.enable(MiniApp.PAPERS, true)
            app.modules.add(Card("papiers.document", "Passeport", due = LocalDate.now().plusDays(60)))
        }
        openApp("Notifications")
        waitForText("Passeport")
        // Plus bas que l'écran : la liste ne construit la ligne qu'en y arrivant.
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText("Papiers et entretien") and hasClickAction())
        compose.onNode(hasText("Papiers et entretien") and hasClickAction()).performClick()
        assertTrue(MiniApp.PAPERS in app.notices.rules.value.muted)
        list.performScrollToNode(hasText("Aucun rappel prévu. Une fiche avec une date en crée un."))
    }

    @Test fun `le chat demande l'heure qui manque, et une question ne cree rien`() {
        say("rdv dentiste demain")
        waitForText("Voilà ce que j'ai compris. À quelle heure ?")
        say("14h30")
        waitForText("Demain, 14:30")
        compose.onNodeWithText("Ignorer").performClick()

        say("Qu'est-ce que j'ai demain ?")
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Rien de prévu demain.", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun `une phrase mal comprise se retrouve dans Reglages, et se supprime`() {
        say("rdv dentiste demain")
        waitForText("Mal compris")
        compose.onNodeWithText("Mal compris").performClick()
        waitForText("Phrase gardée")

        tab("Réglages").performClick()
        compose.onNodeWithText("Phrases mal comprises").performClick()
        waitForText("« rdv dentiste demain »")
        compose.onNodeWithContentDescription("Supprimer « rdv dentiste demain »").performClick()
        waitForText("Aucune pour l'instant. Dans le chat, touche « Mal compris » sous une réponse de Cairn.")

        tab("Cairn").performClick()
        waitForText("Mal compris")
    }

    @Test fun `une proposition se corrige avant d'etre ajoutee`() {
        say("appeler Paul")
        waitForText("Notes · Action")
        compose.onNodeWithText("Modifier").performClick()
        compose.onNode(hasSetTextAction() and hasText("Appeler Paul")).performTextReplacement("Appeler Marie")
        compose.onNodeWithText("Enregistrer").performClick()

        waitForText("Ouvrir Notes")
        compose.onNodeWithText("Appeler Marie").assertExists()
    }

    @Test fun `la tuile rapide ouvre le chat`() {
        tab("Réglages").performClick()
        compose.runOnUiThread {
            val original = compose.activity.intent
            InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(compose.activity, Intent().setAction(ACTION_CAPTURE))
            // ActivityScenario reconnaît l'activité à son intent : sans le remettre, la fermeture bloque.
            compose.activity.intent = original
        }

        compose.waitForIdle()
        tab("Cairn").assertIsSelected()
    }

    private fun write(kind: String, title: String) {
        tab("Aujourd'hui").performClick()
        compose.onNodeWithContentDescription("Ajouter").performClick()
        compose.onNodeWithText("Écrire").performClick()
        compose.onNodeWithText(kind).performClick()
        compose.onNode(hasSetTextAction() and hasText(if (kind == "Départ") "Destination" else "Description courte"))
            .performTextInput(title)
    }

    private fun waitForText(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun `une action s'ajoute, se modifie, se coche et se supprime`() {
        write("Action", "Appeler Paul demain")
        compose.onNodeWithText("Action : Demain").performClick()
        compose.onNodeWithText("Enregistrer").performClick()
        waitForText("Apps")

        openApp("Notes")
        waitForText("Appeler Paul")
        compose.onNodeWithText("À venir", substring = true).assertExists()

        compose.onNodeWithText("Appeler Paul").performClick()
        compose.onNodeWithContentDescription("Modifier").performClick()
        compose.onNode(hasSetTextAction() and hasText("Appeler Paul")).performTextReplacement("Appeler Marie")
        compose.onNodeWithText("Enregistrer").performClick()
        waitForText("Marquer comme fait")
        compose.onNodeWithText("Appeler Marie").assertIsDisplayed()

        compose.onNodeWithText("Marquer comme fait").performClick()
        waitForText("À refaire")

        compose.onNodeWithContentDescription("Supprimer").performClick()
        compose.onNodeWithText("Supprimer").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Appeler Marie").fetchSemanticsNodes().isEmpty() }
        tab("Apps").assertIsSelected()
    }

    @Test fun `un rendez-vous sans acces a l'agenda reste a valider`() {
        write("Note", "RDV dentiste demain à 14h30")
        compose.onNodeWithText("Rendez-vous : Demain, 14:30").performClick()
        compose.onNodeWithText("Enregistrer").performClick()

        waitForText("À valider · 1")
        compose.onNodeWithText("Valider").assertIsDisplayed()
    }

    @Test fun `creer un depart programme ses alarmes`() {
        val alarms = shadowOf(compose.activity.getSystemService(AlarmManager::class.java))
        assertTrue(alarms.scheduledAlarms.none { it.isDeparture() })

        write("Départ", "Porvoo demain à 23h")
        compose.onNodeWithText("Départ : Demain, 23:00").performClick()
        compose.onNodeWithText("Enregistrer").performClick()

        compose.waitUntil(5_000) { alarms.scheduledAlarms.count { it.isDeparture() } == 3 }
    }

    @Test fun `une personne nommee est proposee, puis repond depuis son telephone simule`() {
        fun openPeople() {
            tab("Réglages").performClick()
            compose.onNodeWithText("Personnes et partage").performClick()
        }
        openPeople()
        compose.onNodeWithText("Ajouter une personne").performClick()
        compose.onNode(hasSetTextAction() and hasText("Prénom")).performTextInput("Léa")
        compose.onNodeWithText("Enregistrer").performClick()
        waitForText("Voir son téléphone")

        tab("Aujourd'hui").performClick()
        write("Action", "Léa doit prendre le dessert")
        compose.onNodeWithText("Il faut Léa").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Partager").performScrollTo().performClick()
        compose.onNodeWithText("Visible par Léa").assertExists()
        compose.onNodeWithText("Enregistrer").performClick()
        waitForText("Léa n'a pas répondu")

        openPeople()
        waitForText("1 réponse attendue")
        compose.onNodeWithText("Léa").performClick()
        compose.onNodeWithText("J'accepte").performClick()
        waitForText("De toi · Léa a accepté")

        compose.onNode(hasSetTextAction()).performTextInput("Tu peux garder le chat ?")
        compose.onNodeWithText("Te demander").performClick()
        waitForText("Tu peux garder le chat ?")
        tab("Aujourd'hui").performClick()
        waitForText("On t'attend · 1")
        compose.onNodeWithText("Répondre").performClick()
        compose.onNodeWithText("J'accepte").performClick()
        waitForText("De Léa\nTu as accepté")
        compose.onNodeWithContentDescription("Retour").performClick()
        openPeople()
        compose.onNodeWithText("Léa").performClick()
        waitForText("De Léa · Tu as accepté")
    }

    /** WorkManager programme aussi ses propres alarmes. */
    private fun ShadowAlarmManager.ScheduledAlarm.isDeparture(): Boolean =
        operation?.let { shadowOf(it).savedIntent.component?.className } == VoiceReminderReceiver::class.java.name

    @Test fun `CairnApp expose un orchestrateur utilisable`() = runTest {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()

        assertTrue(app.orchestrator.execute(UserInput("bonjour")) is CairnResult.Error)
    }

    /** Renommer ce composant ferait perdre le raccourci de l'écran d'accueil. */
    @Test fun `l'ecran d'accueil garde son nom et Cairn ne lit plus les notifications`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val launcher = context.packageManager.getLaunchIntentForPackage(context.packageName)

        assertEquals(ComponentName(context.packageName, "dev.cairn.agent.MainActivity"), launcher?.component)
        val services = context.packageManager.queryIntentServices(
            Intent("android.service.notification.NotificationListenerService").setPackage(context.packageName), 0
        )
        assertTrue(services.isEmpty())
    }
}
