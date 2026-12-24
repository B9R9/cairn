package dev.cairn.agent

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import dev.cairn.agent.app.*
import dev.cairn.agent.domains.items.*
import dev.cairn.agent.shared.ui.PresenceState
import java.io.File
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w412dp-h900dp-xhdpi")
class ShotsTemp {
    @get:Rule(order = 0) val wm = object : org.junit.rules.ExternalResource() {
        override fun before() = androidx.work.testing.WorkManagerTestInitHelper.initializeTestWorkManager(androidx.test.core.app.ApplicationProvider.getApplicationContext())
    }
    @get:Rule(order = 1) val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()
    private fun shot(name: String) = compose.runOnUiThread {
        val v = compose.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b)); File("build/shots").mkdirs()
        val s = Bitmap.createScaledBitmap(b, 618, 618 * b.height / b.width, true)
        File("build/shots/$name.jpg").outputStream().use { s.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }
    @Test fun shots() {
        val st = mutableStateOf(PresenceState.LISTENING); val lv = mutableStateOf(0f); val tx = mutableStateOf("")
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.setContent { CairnTheme { VoiceContent(st.value, lv.value, tx.value, null, {}, {}, {}, {}) } } }
        compose.mainClock.advanceTimeBy(500); shot("6-listen"); compose.mainClock.advanceTimeBy(2500); shot("6-listen")
        compose.runOnUiThread { st.value = PresenceState.SPEAKING; lv.value = 0.9f; tx.value = "Penser à réserver le gîte pour le week-end gravel" }
        compose.mainClock.advanceTimeBy(1800); shot("7-speak")
        compose.runOnUiThread { st.value = PresenceState.STOPPED; lv.value = 0f }
        compose.mainClock.advanceTimeBy(2000); shot("8-stop")
    }
}
