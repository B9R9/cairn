package dev.cairn.agent

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.app.*
import dev.cairn.agent.domains.departure.*
import dev.cairn.agent.domains.items.*
import dev.cairn.agent.shared.db.*
import dev.cairn.agent.shared.ui.PresenceState
import java.io.File
import java.time.*
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w412dp-h900dp-xhdpi")
class ShotsTemp {
    @get:Rule(order = 0) val wm = object : org.junit.rules.ExternalResource() {
        override fun before() = androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            val s = Bitmap.createScaledBitmap(b, 618, 618 * b.height / b.width, true)
            File("build/shots").mkdirs()
            File("build/shots/$name.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        }
    }

    @Test fun shots() {
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        val zone = ZoneId.systemDefault(); val today = LocalDate.now()
        fun at(d: Long, h: Int, m: Int = 0) = today.plusDays(d).atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        runBlocking {
            val note = app.items.createWithChildren(
                NewItem(ItemKind.NOTE, "Week-end gravel dans le Jura", "Partir vendredi soir, deux nuits au gîte.\nhttps://www.jura-tourism.com\nGîte : 03 84 12 34 56"),
                listOf(NewItem(ItemKind.ACTION, "Réserver le gîte", dueAt = at(0, 18), dueHasTime = true, importance = Importance.HIGH),
                    NewItem(ItemKind.ACTION, "Réviser les freins du gravel avant le départ de vendredi", dueAt = at(2, 0))))
            app.items.create(NewItem(ItemKind.ACTION, "Renvoyer le contrat signé", dueAt = at(-1, 0)))
            app.items.create(NewItem(ItemKind.NOTE, "Idée : résumé audio du matin", "Lire l'agenda à voix haute au réveil"))
            val done = app.items.create(NewItem(ItemKind.ACTION, "Acheter du pain")); app.items.setDone(done, true)
            app.database.pendingActionDao().insert(PendingActionEntity(type = PendingActionType.CALENDAR_EVENT,
                payloadJson = """{"title":"Dentiste","startIso":"${today.plusDays(5).atTime(14,30).atZone(zone).toOffsetDateTime()}","durationMin":45,"location":"12 rue Pasteur"}""", createdAt = 1))
            app.departures.create(DeparturePlanEntity(label = "Porvoo", contextType = DepartureContext.GRAVEL, departureTimeMillis = at(0, 23, 50),
                checklistCsv = DepartureChecklists.toCsv(DepartureChecklists.defaults(DepartureContext.GRAVEL))))
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Porvoo").fetchSemanticsNodes().isNotEmpty() }
        shot("1-today")
        compose.onNode(hasText("Tout") and hasClickAction()).performClick(); shot("2-all")
        compose.onNode(hasText("Aujourd'hui") and hasClickAction()).performClick()
        compose.onNodeWithText("Week-end gravel dans le Jura").performClick(); shot("3-detail")
        compose.onNodeWithContentDescription("Modifier").performClick(); shot("4-edit")
        compose.onNodeWithContentDescription("Fermer").performClick()
        compose.onNodeWithContentDescription("Retour").performClick()
        compose.onNode(hasText("Tout") and hasClickAction()).performClick(); compose.onNodeWithText("Calendrier").performClick(); shot("5-calendar")
        val state = mutableStateOf(PresenceState.LISTENING); val level = mutableStateOf(0f); val text = mutableStateOf("")
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.setContent { CairnTheme { VoiceContent(state.value, level.value, text.value, null, {}, {}, {}, {}) } } }
        compose.mainClock.advanceTimeBy(500); shot("6-listen"); compose.mainClock.advanceTimeBy(2500); shot("6-listen")
        compose.runOnUiThread { state.value = PresenceState.SPEAKING; level.value = 0.9f; text.value = "Penser à réserver le gîte pour le week-end gravel" }
        compose.mainClock.advanceTimeBy(1800); shot("7-speak")
        compose.runOnUiThread { state.value = PresenceState.STOPPED; level.value = 0f }
        compose.mainClock.advanceTimeBy(2000); shot("8-stop")
    }
}
