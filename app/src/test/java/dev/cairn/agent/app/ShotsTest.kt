package dev.cairn.agent.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.domains.apps.MiniApp
import dev.cairn.agent.domains.modules.Card
import dev.cairn.agent.domains.notifications.Received
import dev.cairn.agent.domains.weather.City
import dev.cairn.agent.shared.ui.Look
import java.io.File
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule(order = 0) val setup = object : ExternalResource() {
        override fun before() {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Helsinki"))
            WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
        }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test fun shots() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        val today = LocalDate.now()
        runBlocking { app.weather.choose(City("Helsinki", "Uusimaa, Finlande", 60.17, 24.94), 0) }
        compose.runOnUiThread {
            listOf(MiniApp.PAPERS, MiniApp.OUTINGS, MiniApp.CELLAR, MiniApp.HEALTH, MiniApp.LIBRARY).forEach { app.modules.enable(it, true) }
            app.modules.addAll(listOf(
                Card("carnet.personne", "Léa", mapOf("gouts" to "les fleurs"), today.plusDays(12)),
                Card("papiers.document", "Passeport", due = today.plusDays(60)), Card("papiers.vehicule", "Contrôle technique", mapOf("vehicule" to "voiture"), today.plusDays(14)),
                Card("sorties.idee", "Musée des sciences", mapOf("pour" to "En famille", "abri" to "Dedans")), Card("sorties.idee", "Expo Picasso", mapOf("abri" to "Dedans"), today.plusDays(20)),
                Card("sante.medicament", "Doliprane", mapOf("heures" to "08:00\n20:00", "personne" to "Tom")),
                Card("cave.bouteille", "Chablis", mapOf("nombre" to "6", "annee" to "2022", "couleur" to "Blanc")), Card("cave.bar", "Gin"), Card("cave.bar", "Tonic"), Card("cave.bar", "Citron"),
                Card("biblio.livre", "Pars vite et reviens tard", mapOf("auteur" to "Fred Vargas", "note" to "5", "etat" to "Lu")),
            ))
            app.notices.record(Received(today.atTime(9, 0), MiniApp.PAPERS, "Assurance de la voiture", "", 99)); app.notices.quiet(true)
        }
        for (look in listOf(Look.DAWN, Look.PEBBLES)) {
            compose.runOnUiThread { app.looks.choose(look) }
            compose.onNode(hasText("Apps") and hasClickAction()).performClick(); shot("$look-0apps"); compose.onNodeWithText("Ajouter des apps").performScrollTo(); shot("$look-0appsbas")
            if (look == Look.DAWN) { compose.onNodeWithText("Ajouter des apps").performScrollTo().performClick(); shot("$look-1catalogue") }
            for (name in if (look == Look.DAWN) listOf("Notifications", "Sorties", "Papiers et entretien", "Cave et bar", "Bibliothèque") else listOf("Cave et bar", "Santé de la famille")) {
                compose.onNode(hasText("Apps") and hasClickAction()).performClick()
                compose.onNode(hasText(name) and hasClickAction()).performScrollTo().performClick(); shot("$look-$name")
            }
            if (look == Look.DAWN) {
                compose.onNode(hasText("Apps") and hasClickAction()).performClick()
                compose.onNode(hasText("Coursy") and hasClickAction()).performScrollTo().performClick()
                compose.onNode(hasText("Recettes") and hasClickAction()).performClick(); Thread.sleep(3000); shot("$look-recettes")
                compose.onNode(hasText("Idées") and hasClickAction()).performClick(); compose.onNodeWithText("Proposer des idées").performClick(); Thread.sleep(3000); shot("$look-idees")
            }
        }
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File("build/shots").mkdirs()
            File("build/shots/${name.filter { it.isLetterOrDigit() || it == '-' }}.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 72, it) }
        }
    }
}
