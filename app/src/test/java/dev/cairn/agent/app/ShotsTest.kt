package dev.cairn.agent.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.domains.items.EntryForm
import dev.cairn.agent.domains.items.EntryKind
import dev.cairn.agent.domains.items.Importance
import dev.cairn.agent.shared.ui.Look
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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

    private fun shot(name: String, wait: Boolean = true) {
        if (wait) compose.waitForIdle()
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File("build/shots").mkdirs()
            File("build/shots/$name.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        }
    }

    @Test fun shots() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        val zone = ZoneId.of("Europe/Helsinki")
        val today = LocalDate.now(zone)
        var look by mutableStateOf(Look.DAWN)
        var now by mutableStateOf(today.atTime(12, 0).atZone(zone).toInstant())
        compose.runOnUiThread {
            compose.activity.setContent { CairnTheme(look, now) { CairnShell(0, 0, 0) {} } }
        }
        fun tab(label: String) = compose.onNode(hasText(label) and hasClickAction()).performClick()
        shot("aube-accueil")
        runBlocking {
            suspend fun add(form: EntryForm) = app.saveEntry.save(form, null, null, zone, emptyMap())
            add(EntryForm(EntryKind.ACTION, "Réserver le gîte", importance = Importance.HIGH, date = today))
            add(EntryForm(EntryKind.ACTION, "Renvoyer le contrat signé", date = today))
            add(EntryForm(EntryKind.ACTION, "Réviser les freins du gravel", date = today))
            add(EntryForm(EntryKind.ACTION, "Trier les photos", date = today))
            add(EntryForm(EntryKind.NOTE, "Week-end gravel dans le Jura"))
            add(EntryForm(EntryKind.DEPARTURE, "Porvoo", date = today, time = LocalTime.of(23, 55)))
        }
        compose.onNodeWithContentDescription("Message à Cairn").performTextInput("Demain dentiste à 14h30, et il faut du lait et des œufs")
        compose.onNodeWithContentDescription("Envoyer").performClick()
        Thread.sleep(1500)
        for ((name, hour, minute) in listOf(Triple("midi", 12, 0), Triple("couchant", 15, 0), Triple("crepuscule", 15, 45), Triple("nuit", 22, 20))) {
            now = today.atTime(hour, minute).atZone(zone).toInstant()
            tab("Cairn"); if (name != "crepuscule") shot("aube-chat-$name")
            tab("Aujourd'hui"); Thread.sleep(300); shot("aube-jour-$name")
            if (name == "midi" || name == "nuit") { tab("Apps"); shot("aube-apps-$name") }
        }
        tab("Réglages"); shot("aube-reglages")
        compose.onNode(hasText("Apparence")).performScrollTo().performClick(); shot("aube-apparence")
        compose.mainClock.autoAdvance = false
        for ((name, theme, hour) in listOf(Triple("jour", Look.DAWN, 12), Triple("nuit", Look.DAWN, 22), Triple("galets", Look.PEBBLES, 12))) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    CairnTheme(theme, today.atTime(hour, 0).atZone(zone).toInstant()) { androidx.compose.runtime.key(name) { WithLaunchScreen(true) {} } }
                }
            }
            compose.mainClock.advanceTimeByFrame()
            compose.mainClock.advanceTimeBy(if (name == "jour") 350 else 1080); shot("0-$name-a", false)
            if (name == "jour") { compose.mainClock.advanceTimeBy(730); shot("0-$name-b", false) }
            compose.mainClock.advanceTimeBy(2000)
        }
        compose.mainClock.autoAdvance = true
        compose.runOnUiThread { compose.activity.setContent { CairnTheme(look, now) { CairnShell(0, 0, 0) {} } } }
        look = Look.PEBBLES
        tab("Cairn"); shot("galets-chat")
        tab("Aujourd'hui"); Thread.sleep(300); shot("galets-jour")
        tab("Apps"); shot("galets-apps")
        compose.onNode(hasText("Notes") and hasClickAction()).performClick(); Thread.sleep(300); shot("galets-notes")
    }
}
