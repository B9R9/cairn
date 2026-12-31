package dev.cairn.agent.domains.weather

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import dev.cairn.agent.R
import dev.cairn.agent.shared.ui.SkyMood
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

private const val FORECAST = """{"latitude":60.2,"longitude":24.9,"timezone":"Europe/Helsinki",
"current":{"time":"2026-12-30T22:30","interval":900,"temperature_2m":-3.4,"weather_code":73},
"daily":{"time":["2026-12-30"],"temperature_2m_min":[-6.2],"temperature_2m_max":[-0.3],"precipitation_probability_max":[80]}}"""

@RunWith(RobolectricTestRunner::class)
class WeatherTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val helsinki = City("Helsinki", "Uusimaa, Finlande", 60.16952, 24.93545)
    private val urls = mutableListOf<String>()
    private var answer: () -> String = { FORECAST }
    private fun reader() = ReadWeather(context) { urls += it; answer() }
    private val start = 1_800_000_000_000L
    private val minute = 60_000L

    /** C'est ce qui garantit que notes, tickets et photos ne partent pas, même par une bibliothèque. */
    @Test fun `seule la meteo a acces a Internet`() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES or PackageManager.GET_META_DATA)
        assertFalse(info.services.orEmpty().any { "datatransport" in it.name && "TransportBackendDiscovery" in it.name })

        val domains = mutableListOf<String>()
        val trusted = mutableListOf<Boolean>()
        var inDomain = false
        val xml = context.resources.getXml(R.xml.network_security_config)
        while (xml.next() != XmlPullParser.END_DOCUMENT) when (xml.eventType) {
            XmlPullParser.START_TAG -> when (xml.name) {
                "domain-config" -> inDomain = true
                "certificates" -> trusted += inDomain
            }
            XmlPullParser.END_TAG -> if (xml.name == "domain-config") inDomain = false
            XmlPullParser.TEXT -> domains += xml.text.trim()
        }
        assertEquals(listOf("open-meteo.com", "api.hel.fi", "api.tvmaze.com", "openlibrary.org"), domains.filter { it.isNotEmpty() })
        assertEquals(listOf(true), trusted)
    }

    @Test fun `sans ville, rien ne part`() = runTest {
        reader().refresh(start)
        assertTrue(urls.isEmpty())
    }

    @Test fun `la ville choisie part arrondie, et sa meteo est gardee`() = runTest {
        reader().choose(helsinki, start)

        assertTrue(urls.single().startsWith("https://api.open-meteo.com/v1/forecast?latitude=60.2&longitude=24.9&"))
        val state = reader().state.value
        assertEquals(helsinki, state.city)
        assertEquals("−3°, neige · −6° à 0°", state.latest?.summary())
        assertEquals(SkyMood.SNOW, state.latest?.mood)
    }

    @Test fun `la meteo est relue apres une demi-heure, et sans reseau la derniere reste un moment`() = runTest {
        val reader = reader()
        reader.choose(helsinki, start)
        reader.refresh(start + 29 * minute)
        assertEquals(1, urls.size)

        answer = { throw IOException("hors ligne") }
        reader.refresh(start + 31 * minute)
        reader.refresh(start + 32 * minute)
        assertEquals(2, urls.size)
        reader.refresh(start + 37 * minute)
        assertEquals(3, urls.size)
        val latest = reader.state.value.latest!!
        assertTrue(latest.isFresh(start + 37 * minute))
        assertFalse(latest.isFresh(start + 200 * minute))
    }

    @Test fun `retirer la ville coupe tout`() = runTest {
        val reader = reader()
        reader.choose(helsinki, start)
        reader.choose(null, start)
        reader.refresh(start + 60 * minute)

        assertEquals(1, urls.size)
        assertEquals(WeatherState(), reader().state.value)
    }

    @Test fun `la recherche distingue aucune ville et pas de reseau`() = runTest {
        answer = { """{"results":[{"name":"Saint-Étienne","latitude":45.43,"longitude":4.39,"country":"France","admin1":"Auvergne-Rhône-Alpes"}]}""" }
        assertEquals(listOf(City("Saint-Étienne", "Auvergne-Rhône-Alpes, France", 45.43, 4.39)), reader().search(" Saint-Étienne "))
        assertTrue(urls.last().endsWith("&name=Saint-%C3%89tienne"))

        answer = { """{"generationtime_ms":0.5}""" }
        assertEquals(emptyList<City>(), reader().search("Xyzzy"))
        answer = { throw IOException("hors ligne") }
        assertNull(reader().search("Paris"))
    }

    @Test fun `chaque code meteo a son ciel, et la pluie a venir est annoncee`() {
        fun weather(code: Int, rain: Int? = null) = Weather(code, 4.0, 1.0, 5.4, rain, start)
        assertEquals(
            listOf(SkyMood.CLEAR, SkyMood.CLOUDS, SkyMood.OVERCAST, SkyMood.FOG, SkyMood.RAIN, SkyMood.RAIN, SkyMood.SNOW, SkyMood.STORM),
            listOf(0, 2, 3, 45, 61, 81, 85, 95).map { weather(it).mood },
        )
        assertEquals("4°, couvert · 1° à 5° · pluie ou neige 70 %", weather(3, 70).summary())
        assertEquals("4°, pluie · 1° à 5°", weather(61, 90).summary())
    }
}
