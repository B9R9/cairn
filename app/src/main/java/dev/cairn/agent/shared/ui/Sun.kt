package dev.cairn.agent.shared.ui

import android.content.Context
import dev.cairn.agent.R
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/** Le ciel à un instant donné. */
data class Sky(
    /** Hauteur du soleil en degrés, négative sous l'horizon. */
    val altitude: Float,
    /** De 0 à 1 : du lever au coucher du soleil le jour, du coucher au lever la nuit. */
    val course: Float,
) {
    val sunUp get() = altitude > HORIZON
    /** Il fait assez sombre pour que l'app passe en couleurs de nuit. */
    val night get() = altitude < DARK
}

/** Le bord du soleil touche l'horizon, réfraction comprise. */
private const val HORIZON = -0.833f
private const val DARK = -4f

class Place(val latitude: Double, val longitude: Double)

/**
 * La ville du fuseau horaire du téléphone : assez précis pour dessiner un ciel, sans demander la position.
 * Fuseau absent de la liste : une latitude moyenne, à la longitude de son décalage horaire.
 */
fun placeOf(context: Context, zone: ZoneId): Place =
    context.resources.openRawResource(R.raw.zones).bufferedReader().useLines { lines ->
        lines.firstOrNull { it.startsWith(zone.id + " ") }?.split(' ')?.let { Place(it[1].toDouble(), it[2].toDouble()) }
    } ?: Place(45.0, zone.rules.getStandardOffset(Instant.now()).totalSeconds / 240.0)

/** Position du soleil, à quelques minutes près. */
fun skyAt(instant: Instant, place: Place): Sky {
    val utc = instant.atOffset(ZoneOffset.UTC)
    val hours = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
    val year = 2 * PI / 365 * (utc.dayOfYear - 1 + (hours - 12) / 24)
    val declination = 0.006918 - 0.399912 * cos(year) + 0.070257 * sin(year) - 0.006758 * cos(2 * year) +
        0.000907 * sin(2 * year) - 0.002697 * cos(3 * year) + 0.00148 * sin(3 * year)
    val equationMinutes = 229.18 * (0.000075 + 0.001868 * cos(year) - 0.032077 * sin(year) -
        0.014615 * cos(2 * year) - 0.040849 * sin(2 * year))
    val solarHours = hours + place.longitude / 15 + equationMinutes / 60
    // Angle horaire : 0 à midi solaire, entre -π et π.
    val angle = (solarHours - 12).mod(24.0).let { if (it > 12) it - 24 else it } * PI / 12
    val latitude = Math.toRadians(place.latitude)
    val altitude = asin(sin(latitude) * sin(declination) + cos(latitude) * cos(declination) * cos(angle))
    // Au-delà du cercle polaire, le soleil peut ne pas se lever, ou ne pas se coucher.
    val half = acos(
        ((sin(Math.toRadians(HORIZON.toDouble())) - sin(latitude) * sin(declination)) / (cos(latitude) * cos(declination)))
            .coerceIn(-1.0, 1.0)
    )
    val degrees = Math.toDegrees(altitude).toFloat()
    val course = if (degrees > HORIZON) (angle + half) / (2 * half)
    else ((if (angle < 0) angle + 2 * PI else angle) - half) / (2 * PI - 2 * half)
    return Sky(degrees, course.takeIf { it.isFinite() }?.toFloat()?.coerceIn(0f, 1f) ?: 0.5f)
}
