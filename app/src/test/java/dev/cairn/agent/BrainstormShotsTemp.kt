package dev.cairn.agent

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.app.*
import dev.cairn.agent.domains.brainstorm.*
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "fr-w412dp-h900dp-xhdpi")
class BrainstormShotsTemp {
    @get:Rule(order = 0) val workManager = object : ExternalResource() {
        override fun before() =
            WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
    }

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) = compose.runOnUiThread {
        val view = compose.activity.window.decorView
        val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(b))
        File("build/shots").mkdirs()
        File("build/shots/$name.jpg").outputStream().use {
            Bitmap.createScaledBitmap(b, 618, 618 * b.height / b.width, true).compress(Bitmap.CompressFormat.JPEG, 80, it)
        }
    }

    @Test fun shots() {
        val app = compose.activity.application as CairnApp
        val s = app.brainstorm
        compose.runOnUiThread {
            s.begin(); s.onListening()
            s.onSegment("il faut absolument réserver le gîte demain à 14h et on pourrait inviter Léa et Paul")
            s.onSegment("le trajet prend trois bonnes heures en voiture")
            s.onSegment("il faut penser à prendre les bidons")
            s.onPartial("et si on partait dès vendredi soir"); s.onLevel(0.8f)
        }
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { compose.activity.setContent { CairnTheme { BrainstormScreen(s, app.items) {} } } }
        compose.mainClock.advanceTimeBy(2500); shot("b1-listen")
        compose.runOnUiThread { s.onStopped() }
        compose.mainClock.advanceTimeBy(1000); shot("b2-review")
        compose.runOnUiThread { s.discard() }
        compose.mainClock.advanceTimeBy(1000); shot("b3-start")
    }
}
