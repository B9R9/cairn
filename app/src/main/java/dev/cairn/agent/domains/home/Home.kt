package dev.cairn.agent.domains.home

import kotlin.math.roundToInt

/** [step] : de combien change « monte » ou « baisse », sans plus de précision. */
internal enum class DeviceKind(val levels: ClosedFloatingPointRange<Double>, val step: Double) {
    LIGHT(0.0..100.0, 20.0), SHUTTER(0.0..100.0, 100.0), HEATING(5.0..30.0, 1.0), PLUG(0.0..0.0, 0.0)
}

/** [level] : la lumière et l'ouverture du volet en %, le chauffage en degrés. Un volet est « allumé » dès qu'il est entrouvert. */
internal data class Device(
    val id: String, val name: String, val room: String, val kind: DeviceKind, val on: Boolean = false, val level: Double = 100.0,
) {
    fun state(): String = when (kind) {
        DeviceKind.LIGHT -> if (!on) "arrêt" else if (level < 100) "marche, ${number(level)} %" else "marche"
        DeviceKind.PLUG -> if (on) "marche" else "arrêt"
        DeviceKind.HEATING -> if (on) "réglé sur ${number(level)}°" else "arrêt"
        DeviceKind.SHUTTER -> if (!on) "fermé" else if (level < 100) "ouvert à ${number(level)} %" else "ouvert"
    }

    fun with(change: HomeChange): Device = when (change) {
        is HomeChange.Switch -> if (kind == DeviceKind.SHUTTER) copy(on = change.on, level = if (change.on) 100.0 else 0.0) else copy(on = change.on)
        is HomeChange.Level -> set(change.level)
        is HomeChange.Step -> when {
            // Baisser ce qui est éteint ne doit pas l'allumer.
            !on && change.by < 0 -> this
            kind == DeviceKind.LIGHT -> set(((if (on) level else 0.0) + change.by).coerceAtLeast(10.0))
            else -> set(level + change.by)
        }
    }

    private fun set(to: Double): Device {
        val next = to.coerceIn(kind.levels)
        // Une lumière mise à 0 s'éteint, et retrouve son intensité en se rallumant.
        return if (kind == DeviceKind.LIGHT && next == 0.0) copy(on = false) else copy(on = next > 0, level = next)
    }
}

private fun number(value: Double) = if (value % 1 == 0.0) "${value.roundToInt()}" else "$value".replace('.', ',')

internal sealed interface HomeChange {
    data class Switch(val on: Boolean) : HomeChange
    data class Level(val level: Double) : HomeChange
    data class Step(val by: Double) : HomeChange
}

/** Ce que la personne demande à la maison. */
internal sealed interface HomeRequest {
    data class Do(val ids: Set<String>, val change: HomeChange) : HomeRequest
    /** [on] : seulement les appareils en marche, ou à l'arrêt. */
    data class Ask(val ids: Set<String>, val on: Boolean? = null) : HomeRequest
    /** Demande comprise, mais impossible : rien ne change, et Cairn dit pourquoi. */
    data class Refuse(val why: String) : HomeRequest
}

/** Aucun appareil réel n'est branché : cette maison ne vit que dans l'app. */
internal val DEMO_HOME = listOf(
    Device("salon-plafonnier", "Plafonnier", "Salon", DeviceKind.LIGHT),
    Device("salon-lecture", "Lampe de lecture", "Salon", DeviceKind.LIGHT, on = true, level = 60.0),
    Device("salon-volet", "Volet", "Salon", DeviceKind.SHUTTER, on = true),
    Device("salon-chauffage", "Chauffage", "Salon", DeviceKind.HEATING, on = true, level = 20.0),
    Device("cuisine-suspension", "Suspension", "Cuisine", DeviceKind.LIGHT, on = true),
    Device("cuisine-cafetiere", "Cafetière", "Cuisine", DeviceKind.PLUG),
    Device("chambre-chevet", "Lampe de chevet", "Chambre", DeviceKind.LIGHT),
    Device("chambre-volet", "Volet", "Chambre", DeviceKind.SHUTTER, on = true),
    Device("chambre-chauffage", "Chauffage", "Chambre", DeviceKind.HEATING, on = true, level = 18.0),
    Device("entree-applique", "Applique", "Entrée", DeviceKind.LIGHT),
)

/** La ligne de Maison sur l'écran Apps. */
internal fun homeNews(devices: List<Device>): String {
    val lights = devices.count { it.kind == DeviceKind.LIGHT && it.on }
    return "Démonstration : " + when (lights) { 0 -> "tout est éteint"; 1 -> "1 lumière allumée"; else -> "$lights lumières allumées" }
}
