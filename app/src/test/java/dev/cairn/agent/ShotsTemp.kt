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
import dev.cairn.agent.domains.sharing.*
import kotlinx.coroutines.flow.first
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
            app.sharing.savePerson(PersonEntity(name = "Léa", nicknames = "ma sœur")); app.sharing.savePerson(PersonEntity(name = "Paul"))
            val (lea, paul) = app.sharing.people.first()
            app.sharing.receive(lea, NewItem(ItemKind.ACTION, "Garder le chat ce week-end", dueAt = at(2, 18), dueHasTime = true), PersonRole.NEEDED)
            val a = app.items.create(NewItem(ItemKind.ACTION, "Réserver le gîte", dueAt = at(0, 18), dueHasTime = true, shared = true))
            app.sharing.setPeople(a, mapOf(paul.id to PersonRole.NEEDED, lea.id to PersonRole.CONCERNED), false)
            val b = app.items.create(NewItem(ItemKind.ACTION, "Paul doit rendre la remorque", shared = true))
            app.sharing.setPeople(b, mapOf(paul.id to PersonRole.NEEDED), false); app.sharing.respond(b, paul.id, Response.DECLINED)
            app.items.create(NewItem(ItemKind.NOTE, "Idée cadeau pour Léa", "Un livre"))
            val c = app.items.create(NewItem(ItemKind.ACTION, "Apéro chez les voisins", dueAt = at(1, 18, 30), dueHasTime = true, shared = true))
            app.sharing.setPeople(c, mapOf(lea.id to PersonRole.CONCERNED), false)
        }
        compose.waitUntil(5000) { compose.onAllNodesWithText("Répondre").fetchSemanticsNodes().isNotEmpty() }
        shot("1-today")
        compose.onNodeWithText("Répondre").performClick(); shot("2-received")
        compose.onNodeWithContentDescription("Retour").performClick()
        compose.onNodeWithContentDescription("Ajouter").performClick(); compose.onNodeWithText("Écrire").performClick()
        compose.onNodeWithText("Action").performClick()
        compose.onNode(hasSetTextAction() and hasText("Description courte")).performTextInput("Dîner demain à 19h, Léa doit prendre le dessert")
        compose.onNodeWithText("Action : Demain, 19:00").performClick()
        compose.onNodeWithText("Partager").performScrollTo().performClick(); shot("3-editor")
        compose.onNodeWithText("Enregistrer").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithText("Réglages").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Réglages") and hasClickAction()).performClick(); shot("4-settings")
        compose.onNodeWithText("Personnes et partage").performClick(); shot("5-people")
        compose.onNodeWithText("Léa").performClick(); shot("6-peer")
    }
}
