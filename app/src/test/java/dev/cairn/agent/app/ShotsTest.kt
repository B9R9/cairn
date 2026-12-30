package dev.cairn.agent.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.cairn.agent.domains.agenda.calendarEvent
import dev.cairn.agent.domains.items.*
import dev.cairn.agent.domains.weather.Weather
import dev.cairn.agent.domains.weather.WeatherScreen
import dev.cairn.agent.shared.ui.Look
import dev.cairn.agent.shared.ui.SkyMood
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone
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
        val zone = ZoneId.of("Europe/Helsinki")
        val today = LocalDate.of(2026, 12, 30)
        fun at(h: Int, m: Int = 0) = today.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
        var id = 1L
        fun event(t: String, b: Long, e: Long) = FeedEntry.Event(calendarEvent(id++, t, b, e, false, null, null, zone))
        val feed = listOf(
            event("Point d'équipe", at(9), at(9, 30)), event("Dentiste", at(10, 30), at(11, 15)), event("Déjeuner avec Paul", at(12), at(13, 30)),
            event("Appel du garage", at(16), at(16, 15)), event("Dîner chez Léa", at(19), at(22)),
            FeedEntry.Own(ItemEntity(id++, ItemKind.ACTION, "Réserver le gîte", "", Importance.HIGH, at(0), false, false, createdAt = at(1), updatedAt = at(1))),
        )
        val shots = SkyMood.entries.flatMap { listOf(Triple(Look.DAWN, it, 12), Triple(Look.DAWN, it, 21)) } + Triple(Look.PEBBLES, SkyMood.SNOW, 12)
        val codes = mapOf(SkyMood.CLEAR to 0, SkyMood.CLOUDS to 2, SkyMood.OVERCAST to 3, SkyMood.FOG to 45, SkyMood.RAIN to 63, SkyMood.SNOW to 73, SkyMood.STORM to 95)
        for ((look, mood, hour) in shots) {
            compose.runOnUiThread {
                compose.activity.setContent {
                    CairnTheme(look, today.atTime(hour, 0).atZone(zone).toInstant(), null, mood) {
                        Surface { TodayScreen(feed, today, zone, rememberLazyListState(), true, {}, FeedActions({}, { _, _ -> }, {}), Weather(codes.getValue(mood), -3.0, -6.0, -1.0, 40, 0).summary()) }
                    }
                }
            }
            shot("$look-${mood.ordinal}$mood-$hour", if (look == Look.DAWN) 1000 else 1784)
        }
        val app = ApplicationProvider.getApplicationContext<CairnApp>()
        compose.runOnUiThread { compose.activity.setContent { CairnTheme(Look.DAWN, today.atTime(12, 0).atZone(zone).toInstant()) { Surface { WeatherScreen(app.weather) {} } } } }
        shot("reglage", 1200)
    }

    private fun shot(name: String, height: Int) {
        compose.waitForIdle()
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, height.coerceAtMost(view.height), Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File("build/shots").mkdirs()
            File("build/shots/$name.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        }
    }
}
