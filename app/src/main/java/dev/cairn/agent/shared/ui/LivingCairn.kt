package dev.cairn.agent.shared.ui

import android.provider.Settings
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class PresenceState(internal val energy: Float, internal val description: String) {
    PREPARING(0.35f, "Cairn se prépare à écouter"),
    LISTENING(0.7f, "Cairn écoute"),
    SPEAKING(1f, "Cairn t'entend"),
    STOPPED(0f, "Cairn n'écoute pas"),
}

/**
 * Présence de Cairn : les courbes de niveau d'un relief, comme sur une carte de sentier. Elles ondulent
 * lentement à l'écoute, se propagent avec la voix et se figent quand le micro est coupé.
 * [level] est le niveau sonore, de 0 à 1. Sans animations système, l'image reste fixe.
 */
@Composable
fun LivingCairn(state: PresenceState, level: Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val animated = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
    val energy by animateFloatAsState(state.energy, tween(700), label = "énergie")
    val voice by animateFloatAsState(
        if (state == PresenceState.STOPPED || !animated) 0f else level.coerceIn(0f, 1f),
        spring(stiffness = Spring.StiffnessLow), label = "voix",
    )
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(state == PresenceState.STOPPED, animated) {
        if (state == PresenceState.STOPPED || !animated) return@LaunchedEffect
        val offset = time
        var start = 0L
        while (true) {
            withInfiniteAnimationFrameNanos { now ->
                if (start == 0L) start = now
                time = offset + (now - start) / 1e9f
            }
        }
    }

    val off = MaterialTheme.colorScheme.surfaceVariant
    val on = MaterialTheme.colorScheme.primary
    val far = MaterialTheme.colorScheme.secondary
    val heart = MaterialTheme.colorScheme.tertiary
    val bright = MaterialTheme.colorScheme.onSurface
    val path = remember { Path() }
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = state.description }) {
        val half = size.width / 2
        fun place(point: Offset) = Offset(half + point.x * half, half + point.y * half)

        val summit = place(contourPoint(0, null, time, energy, voice))
        val glow = half * (0.34f + 0.16f * voice)
        drawCircle(
            Brush.radialGradient(listOf(heart.copy(alpha = energy * (0.35f + 0.35f * voice)), Color.Transparent), summit, glow),
            glow, summit,
        )
        for (contour in CONTOURS - 1 downTo 0) {
            path.rewind()
            for (step in 0 until STEPS) {
                val point = place(contourPoint(contour, step * 2 * PI.toFloat() / STEPS, time, energy, voice))
                if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            path.close()
            val light = contourLight(contour, time, energy, voice)
            val tint = contourTint(contour, energy, heart, on, far)
            val color = if (light < 0.6f) lerp(off, tint, light / 0.6f) else lerp(tint, bright, (light - 0.6f) / 0.8f)
            drawPath(
                path, color.copy(alpha = 1f - 0.55f * contour / CONTOURS),
                style = Stroke((1.4f + 1.4f * voice * light).dp.toPx(), join = StrokeJoin.Round),
            )
        }
    }
}

internal const val CONTOURS = 9
private const val STEPS = 120

/**
 * Point d'une courbe de niveau à l'[angle] donné, ou son centre si [angle] est null, dans un repère de -1 à 1.
 * La courbe 0 entoure le sommet. Les déphasages entre courbes voisines restent faibles pour qu'elles
 * ne se croisent jamais. Fonction pure : même instant, même image.
 */
internal fun contourPoint(contour: Int, angle: Float?, time: Float, energy: Float, voice: Float): Offset {
    val spread = (contour + 1f) / CONTOURS
    val center = Offset(
        (1 - spread) * (0.07f + 0.03f * energy * sin(time * 0.6f)),
        (1 - spread) * (-0.09f + 0.03f * energy * cos(time * 0.45f)),
    )
    if (angle == null) return center
    val base = 0.10f + 0.68f * spread +
        0.012f * energy * sin(time * 1.3f - contour * 0.35f) +
        0.02f * voice * sin(time * 4f - contour * 0.7f)
    val relief = sin(2 * angle + time * 0.5f + contour * 0.10f) +
        0.7f * sin(3 * angle - time * 0.7f + contour * 0.13f) +
        0.5f * voice * sin(5 * angle + time * 1.9f - contour * 0.15f)
    val radius = base * (1 + (0.045f + 0.03f * energy + 0.02f * voice) * relief)
    return center + Offset(radius * cos(angle), radius * sin(angle))
}

/** Lumière d'une courbe, de 0 à 1 : plus vive au sommet, avec une onde qui s'en éloigne quand la voix porte. */
internal fun contourLight(contour: Int, time: Float, energy: Float, voice: Float): Float {
    val spread = (contour + 1f) / CONTOURS
    val wave = 0.5f + 0.5f * sin(time * 5f - contour * 0.9f)
    return (0.25f + 0.55f * energy * (1 - 0.75f * spread) + 0.45f * voice * wave * (1 - 0.4f * spread)).coerceIn(0f, 1f)
}

/** Teinte d'une courbe : [heart] au sommet tant que le micro écoute, puis [near], puis [far] au bord. */
private fun contourTint(contour: Int, energy: Float, heart: Color, near: Color, far: Color): Color {
    val spread = contour / (CONTOURS - 1f)
    val warmth = (1 - spread / 0.35f).coerceIn(0f, 1f) * (energy / PresenceState.LISTENING.energy).coerceIn(0f, 1f)
    return lerp(lerp(near, far, spread), heart, warmth)
}
