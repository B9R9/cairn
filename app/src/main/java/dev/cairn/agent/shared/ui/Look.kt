package dev.cairn.agent.shared.ui

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Les thèmes de l'app, au choix dans Réglages. */
enum class Look(val label: String, val description: String) {
    DAWN("Aube", "Un paysage qui suit l'heure et la météo, et la nuit quand il fait nuit"),
    PEBBLES("Galets", "Clair et coloré, avec des formes rondes"),
}

val LocalLook = staticCompositionLocalOf { Look.DAWN }
/** Le temps qu'il fait, tel que le paysage le montre. */
enum class SkyMood { CLEAR, CLOUDS, OVERCAST, FOG, RAIN, SNOW, STORM }

/** Dégagé tant qu'aucune météo n'est connue. */
val LocalMood = staticCompositionLocalOf { SkyMood.CLEAR }
val LocalSky = staticCompositionLocalOf { Sky(altitude = 10f, course = 0.5f) }
/** L'heure affichée, relue chaque minute. */
val LocalNow = staticCompositionLocalOf<Instant> { Instant.now() }

/** Garde le thème choisi. */
class LookStore(context: Context) {
    private val prefs = context.getSharedPreferences("apparence", Context.MODE_PRIVATE)
    private val _look = MutableStateFlow(Look.entries.find { it.name == prefs.getString(KEY, null) } ?: Look.DAWN)
    val look: StateFlow<Look> = _look.asStateFlow()

    fun choose(look: Look) {
        prefs.edit { putString(KEY, look.name) }
        _look.value = look
    }

    private companion object { const val KEY = "theme" }
}

/** Du haut de la pile vers le bas. */
val PEBBLE_COLORS = listOf(Color(0xFFFFCB3D), Color(0xFFFFA9CC), Color(0xFF9FD0FF))

/** Un galet : quatre coins arrondis différemment. [variant] choisit la silhouette. */
class PebbleShape(private val variant: Int) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val (tops, sides) = SILHOUETTES[variant.mod(SILHOUETTES.size)]
        fun width(i: Int) = with(density) { tops[i].dp.toPx() }.coerceAtMost(size.width / 2)
        // Un grand galet garde des coins, sans devenir un ovale où le texte déborderait.
        fun height(i: Int) = (size.height * sides[i]).coerceAtMost(with(density) { 90.dp.toPx() })
        return Outline.Rounded(
            RoundRect(
                0f, 0f, size.width, size.height,
                topLeftCornerRadius = CornerRadius(width(0), height(0)),
                topRightCornerRadius = CornerRadius(width(1), height(1)),
                bottomRightCornerRadius = CornerRadius(width(2), height(2)),
                bottomLeftCornerRadius = CornerRadius(width(3), height(3)),
            )
        )
    }

    private companion object {
        /** Largeur des coins en dp, puis leur part de la hauteur : haut gauche, haut droite, bas droite, bas gauche. */
        val SILHOUETTES = listOf(
            listOf(48, 62, 52, 66) to listOf(0.52f, 0.46f, 0.54f, 0.48f),
            listOf(66, 48, 62, 50) to listOf(0.47f, 0.54f, 0.46f, 0.53f),
            listOf(54, 68, 48, 60) to listOf(0.50f, 0.45f, 0.55f, 0.50f),
        )
    }
}
