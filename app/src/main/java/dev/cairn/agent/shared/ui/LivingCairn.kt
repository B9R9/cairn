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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

enum class PresenceState(internal val energy: Float, internal val description: String) {
    PREPARING(0.35f, "Cairn se prépare à écouter"),
    LISTENING(0.7f, "Cairn écoute"),
    SPEAKING(1f, "Cairn t'entend"),
    STOPPED(0f, "Cairn n'écoute pas"),
}

/**
 * Présence de Cairn : des pierres empilées, faites de points lumineux. Elles respirent à l'écoute,
 * se soulèvent avec la voix et s'éteignent quand le micro est coupé.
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
    val bright = MaterialTheme.colorScheme.onPrimaryContainer
    Canvas(modifier.aspectRatio(1f).semantics { contentDescription = state.description }) {
        drawCircle(
            Brush.radialGradient(listOf(on.copy(alpha = 0.10f * energy + 0.10f * voice), Color.Transparent)),
        )
        val step = size.width / GRID
        for (row in 0 until GRID) for (column in 0 until GRID) {
            val x = (column + 0.5f) / GRID * 2 - 1
            val y = (row + 0.5f) / GRID * 2 - 1
            val light = cairnLight(x, y, time, energy, voice)
            if (light < 0.04f) continue
            val color = if (light < 0.6f) lerp(off, on, light / 0.6f) else lerp(on, bright, (light - 0.6f) / 0.4f)
            drawCircle(color, step * (0.14f + 0.28f * light), Offset((column + 0.5f) * step, (row + 0.5f) * step))
        }
    }
}

private const val GRID = 44

/** Pierre : centre et demi-axes, dans un repère de -1 à 1 (y vers le bas). */
private class Stone(val x: Float, val y: Float, val rx: Float, val ry: Float)

private val STONES = listOf(
    Stone(0.00f, 0.56f, 0.60f, 0.170f),
    Stone(-0.05f, 0.21f, 0.45f, 0.150f),
    Stone(0.05f, -0.10f, 0.32f, 0.130f),
    Stone(-0.02f, -0.36f, 0.19f, 0.105f),
)

/** Lumière d'un point, de 0 à 1. Fonction pure : même instant, même image. */
internal fun cairnLight(x: Float, y: Float, time: Float, energy: Float, voice: Float): Float {
    var light = 0f
    STONES.forEachIndexed { index, stone ->
        val breath = sin(time * 1.3f - index * 0.7f) * 0.012f * energy
        val centerX = stone.x + sin(time * 0.6f + index * 1.9f) * 0.012f * energy
        val centerY = stone.y + breath - index * 0.055f * voice
        // Exposant 2,5 : un galet, plus carré qu'une ellipse.
        val distance = (abs((x - centerX) / stone.rx).pow(2.5f) + abs((y - centerY) / stone.ry).pow(2.5f)).pow(0.4f)
        // Bord fondu sur un point : la pierre glisse au lieu de sauter d'une case à l'autre.
        val edge = ((1.12f - distance) / 0.2f).coerceIn(0f, 1f)
        if (edge > 0f) {
            val shimmer = 0.5f + 0.5f * sin(x * 7f + time * 1.7f + index * 2f) * sin(y * 9f - time * 1.1f)
            val rim = distance.coerceAtMost(1f).pow(5f)
            light = maxOf(light, edge * (0.16f + energy * (0.16f + 0.26f * shimmer + 0.30f * rim) + 0.25f * voice * shimmer))
        }
    }
    if (light == 0f && voice > 0.02f) {
        // Ondes qui partent du cairn quand la voix porte.
        val radius = hypot(x, y - 0.1f)
        val wave = sin(radius * 16f - time * 6f).coerceAtLeast(0f)
        light = wave * wave * voice * 0.55f * exp(-radius * 1.1f) * (1f - radius).coerceAtLeast(0f) * 2f
    }
    return light.coerceIn(0f, 1f)
}
