package dev.cairn.agent.domains.weather

import dev.cairn.agent.shared.ui.SkyMood
import java.util.Locale
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

/** Une ville choisie dans Réglages. [region] la distingue de ses homonymes. */
data class City(val name: String, val region: String, val latitude: Double, val longitude: Double)

/** Le temps qu'il fait, et la journée en bref. [code] : code météo international (WMO). */
data class Weather(val code: Int, val temperature: Double, val low: Double, val high: Double, val rainChance: Int?, val readAt: Long) {
    val mood: SkyMood get() = when (code) {
        0, 1 -> SkyMood.CLEAR
        2 -> SkyMood.CLOUDS
        45, 48 -> SkyMood.FOG
        in 51..67, in 80..82 -> SkyMood.RAIN
        in 71..77, 85, 86 -> SkyMood.SNOW
        in 95..99 -> SkyMood.STORM
        else -> SkyMood.OVERCAST
    }

    /** Un temps lu il y a trop longtemps ne dit plus rien du ciel. */
    fun isFresh(now: Long) = now - readAt in -HOUR..3 * HOUR

    /** « 4°, couvert · entre 1° et 5° · pluie ou neige possible (70 %) ». */
    fun summary(): String = listOfNotNull(
        "${degrees(temperature)}, ${label()}",
        "entre ${degrees(low)} et ${degrees(high)}",
        rainChance?.takeIf { it >= 30 && mood !in WET }?.let { "pluie ou neige possible ($it %)" },
    ).joinToString(" · ")

    private fun label() = when (code) {
        0 -> "ciel dégagé"
        1 -> "peu nuageux"
        2 -> "nuageux par moments"
        45, 48 -> "brouillard"
        in 51..55 -> "bruine"
        56, 57, 66, 67 -> "pluie verglaçante"
        in 61..65 -> "pluie"
        in 71..77 -> "neige"
        in 80..82 -> "averses"
        85, 86 -> "averses de neige"
        in 95..99 -> "orage"
        else -> "couvert"
    }

    private companion object {
        const val HOUR = 3_600_000L
        val WET = setOf(SkyMood.RAIN, SkyMood.SNOW, SkyMood.STORM)
    }
}

private fun degrees(value: Double) = value.roundToInt().let { if (it < 0) "−${-it}°" else "$it°" }

/** La position est arrondie au dixième de degré, une dizaine de kilomètres : assez pour la météo. */
internal fun forecastUrl(city: City): String = String.format(
    Locale.ROOT,
    "https://api.open-meteo.com/v1/forecast?latitude=%.1f&longitude=%.1f&current=temperature_2m,weather_code" +
        "&daily=temperature_2m_min,temperature_2m_max,precipitation_probability_max&timezone=auto&forecast_days=1",
    city.latitude, city.longitude,
)

internal fun readForecast(json: String, now: Long): Weather {
    val root = JSONObject(json)
    val current = root.getJSONObject("current")
    val day = root.getJSONObject("daily")
    val rain = day.optJSONArray("precipitation_probability_max")
    return Weather(
        current.getInt("weather_code"), current.getDouble("temperature_2m"),
        day.getJSONArray("temperature_2m_min").getDouble(0), day.getJSONArray("temperature_2m_max").getDouble(0),
        rain?.takeIf { it.length() > 0 && !it.isNull(0) }?.getInt(0), now,
    )
}

/** Sans résultat, la réponse n'a pas de liste du tout. */
internal fun readCities(json: String): List<City> {
    val results = JSONObject(json).optJSONArray("results") ?: JSONArray()
    return (0 until results.length()).map { results.getJSONObject(it) }.map {
        City(
            it.getString("name"), listOf(it.optString("admin1"), it.optString("country")).filter(String::isNotBlank).joinToString(", "),
            it.getDouble("latitude"), it.getDouble("longitude"),
        )
    }
}
