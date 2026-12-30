package dev.cairn.agent.domains.weather

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class WeatherState(val city: City? = null, val latest: Weather? = null)

/**
 * La météo de la ville choisie, chez Open-Meteo. Sans ville, rien ne part.
 * C'est le seul accès à Internet de Cairn : `network_security_config.xml` refuse toute autre adresse.
 */
class ReadWeather(context: Context, private val fetch: (String) -> String = ::download) {
    private val prefs = context.getSharedPreferences("meteo", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<WeatherState> = _state.asStateFlow()

    private var lastTry = 0L

    /** Relit la météo si elle a plus d'une demi-heure. Sans réseau, garde la dernière et réessaie plus tard. */
    suspend fun refresh(now: Long) {
        val (city, latest) = _state.value
        if (city == null || latest != null && now - latest.readAt in 0 until 30 * MINUTE || now - lastTry in 0 until 5 * MINUTE) return
        lastTry = now
        val weather = attempt { readForecast(fetch(forecastUrl(city)), now) } ?: return
        // La ville a pu changer pendant la lecture.
        _state.update { if (it.city == city) it.copy(latest = weather) else it }
        save()
    }

    /** Null si la recherche a échoué, vide si aucune ville ne porte ce nom. */
    suspend fun search(name: String): List<City>? = attempt {
        readCities(fetch("https://geocoding-api.open-meteo.com/v1/search?count=6&language=fr&name=" + URLEncoder.encode(name.trim(), "UTF-8")))
    }

    /** [city] null : plus de météo, et plus rien ne part. */
    suspend fun choose(city: City?, now: Long) {
        _state.value = WeatherState(city)
        lastTry = 0
        save()
        refresh(now)
    }

    private suspend fun <T> attempt(read: () -> T): T? = withContext(Dispatchers.IO) {
        try {
            read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Cairn", "Météo indisponible", e)
            null
        }
    }

    private fun save() = prefs.edit {
        clear()
        val (city, latest) = _state.value
        if (city != null) putString(
            "ville", JSONObject().put("name", city.name).put("region", city.region).put("lat", city.latitude).put("lon", city.longitude).toString(),
        )
        if (latest != null) putString(
            "temps",
            JSONObject().put("code", latest.code).put("now", latest.temperature).put("low", latest.low).put("high", latest.high)
                .put("rain", latest.rainChance).put("at", latest.readAt).toString(),
        )
    }

    private fun load(): WeatherState = runCatching {
        WeatherState(
            prefs.getString("ville", null)?.let(::JSONObject)?.let {
                City(it.getString("name"), it.getString("region"), it.getDouble("lat"), it.getDouble("lon"))
            },
            prefs.getString("temps", null)?.let(::JSONObject)?.let {
                Weather(
                    it.getInt("code"), it.getDouble("now"), it.getDouble("low"), it.getDouble("high"),
                    if (it.has("rain")) it.getInt("rain") else null, it.getLong("at"),
                )
            },
        )
    }.getOrDefault(WeatherState())

    private companion object { const val MINUTE = 60_000L }
}

private fun download(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        // Sans cela, Android enverrait le modèle du téléphone.
        connection.setRequestProperty("User-Agent", "Cairn")
        check(connection.responseCode == 200) { "Réponse ${connection.responseCode}" }
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
