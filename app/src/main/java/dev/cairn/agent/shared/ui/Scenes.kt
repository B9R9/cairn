package dev.cairn.agent.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Couleurs du paysage : le ciel de haut en bas, puis les reliefs du plus loin au plus proche. */
internal data class SkyColors(val top: Color, val bottom: Color, val ridges: List<Color>)

private fun colors(top: Long, bottom: Long, vararg ridges: Long) = SkyColors(Color(top), Color(bottom), ridges.map { Color(it) })

private val DAY = colors(0xFFA5D4F2, 0xFFFFEDE4, 0xFFB9BFE0, 0xFF9C94C9, 0xFF7A6BAA)
private val GOLD = colors(0xFFFFC3A6, 0xFFFFE3C2, 0xFFF6A596, 0xFFDB7F8F, 0xFFA95C86)
private val ROSE = colors(0xFFD9A3C4, 0xFFFFB9A3, 0xFFD98799, 0xFFA9608C, 0xFF74427A)
private val DUSK = colors(0xFF3B2460, 0xFFA8557F, 0xFF7A3F74, 0xFF552E66, 0xFF38204F)
private val NIGHT = colors(0xFF120F2E, 0xFF3A2E72, 0xFF4A3D88, 0xFF372D6B, 0xFF272050)

/**
 * Couleurs selon la hauteur du soleil. Elles changent d'un coup quand l'app passe en couleurs de nuit :
 * entre les deux, ni un texte clair ni un texte foncé ne se lirait bien sur le ciel.
 */
internal fun skyColors(altitude: Float): SkyColors = when {
    altitude >= 6f -> DAY
    altitude >= 1f -> mix(GOLD, DAY, (altitude - 1f) / 5f)
    altitude >= -4f -> mix(ROSE, GOLD, (altitude + 4f) / 5f)
    altitude >= -12f -> mix(NIGHT, DUSK, (altitude + 12f) / 8f)
    else -> NIGHT
}

private val GREY_DAY = colors(0xFFC2CBDA, 0xFFECE7EA, 0xFFB4B9CF, 0xFF938FB5, 0xFF6F6796)
private val GREY_NIGHT = colors(0xFF1A1930, 0xFF35324F, 0xFF403D5E, 0xFF312E4C, 0xFF242139)
private val STORM_DAY = colors(0xFFABB1C9, 0xFFD9CFDD, 0xFF8F8FB0, 0xFF6D6A94, 0xFF4F4878)

/** Les mêmes couleurs sous la météo [mood]. Le haut du ciel reste clair le jour et sombre la nuit : le titre s'y lit. */
internal fun skyColors(sky: Sky, mood: SkyMood): SkyColors {
    val clear = skyColors(sky.altitude)
    val grey = when {
        sky.night -> GREY_NIGHT
        mood == SkyMood.STORM -> STORM_DAY
        else -> GREY_DAY
    }
    val dull = mix(clear, grey, when (mood) {
        SkyMood.CLEAR -> 0f
        SkyMood.CLOUDS -> 0.2f
        SkyMood.OVERCAST, SkyMood.SNOW -> 0.75f
        SkyMood.FOG, SkyMood.RAIN -> 0.8f
        SkyMood.STORM -> 0.95f
    })
    // La neige se pose sur les reliefs.
    return if (mood != SkyMood.SNOW) dull
    else dull.copy(ridges = dull.ridges.map { lerp(it, Color.White, if (sky.night) 0.22f else 0.5f) })
}

private fun mix(from: SkyColors, to: SkyColors, share: Float) = SkyColors(
    lerp(from.top, to.top, share), lerp(from.bottom, to.bottom, share),
    from.ridges.zip(to.ridges) { a, b -> lerp(a, b, share) },
)

/** Hauteur d'une crête au point [x], en dp, entre -1 et 1 environ. */
private fun crest(x: Float, seed: Float) =
    0.6f * sin(x / 70 + seed) + 0.3f * sin(x / 31 + seed * 2.3f) + 0.18f * sin(x / 15 + seed * 3)

private fun DrawScope.ridge(path: Path, base: Float, amplitude: Dp, seed: Float, color: Color) {
    path.rewind()
    path.moveTo(0f, size.height)
    val step = 6.dp.toPx()
    var x = 0f
    while (x < size.width + step) {
        path.lineTo(x, base - amplitude.toPx() * crest(x / density, seed))
        x += step
    }
    path.lineTo(x, size.height)
    path.close()
    drawPath(path, color)
}

/** Place des étoiles, en parts de la largeur et du ciel. */
private val STARS = listOf(
    0.06f to 0.16f, 0.15f to 0.62f, 0.24f to 0.08f, 0.33f to 0.78f, 0.41f to 0.5f, 0.52f to 0.12f, 0.58f to 0.7f,
    0.66f to 0.34f, 0.74f to 0.1f, 0.8f to 0.6f, 0.88f to 0.26f, 0.95f to 0.72f, 0.92f to 0.06f, 0.7f to 0.85f,
)

/**
 * Le paysage du thème Aube. Le soleil, ou la lune, se déplace de gauche à droite entre [skyTop], en pixels,
 * et l'horizon, placé [picture] plus bas. Le premier plan se fond dans [ground].
 */
@Composable
internal fun DawnScene(sky: Sky, ground: Color, picture: Dp, modifier: Modifier = Modifier, mood: SkyMood = LocalMood.current, skyTop: () -> Float = { 0f }) {
    val path = remember { Path() }
    Canvas(modifier) {
        val colors = skyColors(sky, mood)
        val top = skyTop()
        val horizon = (top + picture.toPx() * 0.8f).coerceAtMost(size.height * 0.8f)
        clipRect {
            drawRect(Brush.verticalGradient(listOf(colors.top, colors.bottom), endY = horizon + 30.dp.toPx()))
            val shine = when (mood) {
                SkyMood.CLEAR -> 1f
                SkyMood.CLOUDS -> 0.6f
                else -> 0f
            }
            val stars = ((-4f - sky.altitude) / 8f).coerceIn(0f, 1f) * shine
            if (stars > 0f) STARS.forEachIndexed { i, (x, y) ->
                drawCircle(Color.White.copy(alpha = stars * (0.45f + 0.15f * (i % 4))), (0.9f + 0.35f * (i % 3)).dp.toPx(), Offset(x * size.width, y * horizon))
            }
            val radius = (picture.toPx() * 0.27f).coerceIn(14.dp.toPx(), 42.dp.toPx())
            val rise = sin(PI.toFloat() * sky.course)
            val center = Offset(
                size.width * (0.12f + 0.76f * sky.course),
                horizon + radius + (top + radius - horizon - radius) * rise,
            )
            // Sous un ciel couvert, l'astre n'est plus qu'une lueur.
            val glow = if (mood <= SkyMood.CLOUDS) 1f else 0.3f
            if (sky.sunUp) drawCircle(Color(0xFFFFF6DF), radius, center, glow) else moon(center, radius * 0.8f, glow)
            if (mood != SkyMood.CLEAR) weather(path, mood, sky.night, top, horizon, center)
            val depth = size.height - horizon
            colors.ridges.forEachIndexed { i, color ->
                ridge(path, horizon + depth * i * 0.28f, (18 - 4 * i).dp, i * 1.9f + 0.5f, color)
            }
            if (mood == SkyMood.FOG) for (i in 0..3) {
                val y = horizon - 26.dp.toPx() + i * 20.dp.toPx()
                val left = size.width * (0.18f * (i % 3) - 0.1f)
                drawRoundRect(
                    Color.White.copy(alpha = if (sky.night) 0.13f else 0.5f), Offset(left, y),
                    Size(size.width * (0.75f + 0.1f * (i % 2)), 11.dp.toPx()), CornerRadius(6.dp.toPx()),
                )
            }
            ridge(path, size.height - 10.dp.toPx(), 7.dp, 6.2f, ground)
        }
    }
}

/** Nuages, puis ce qui en tombe, entre [top] et [horizon]. Le premier nuage passe devant l'astre, placé en [orb]. */
private fun DrawScope.weather(path: Path, mood: SkyMood, night: Boolean, top: Float, horizon: Float, orb: Offset) {
    val room = horizon - top
    if (room < 40.dp.toPx()) return // En-tête réduit : les couleurs suffisent.
    val heavy = mood == SkyMood.RAIN || mood == SkyMood.STORM
    val color = when {
        night -> if (heavy) Color(0xFF4A4668) else Color(0xFF5D5880)
        mood == SkyMood.STORM -> Color(0xFF7C7A9C)
        heavy -> Color(0xFF9FA3BE)
        else -> Color.White
    }
    if (mood != SkyMood.FOG) {
        val width = (room * 0.95f).coerceIn(60.dp.toPx(), 130.dp.toPx())
        val base = top + room * 0.42f
        if (mood == SkyMood.CLOUDS) {
            cloud(path, Offset(orb.x + width * 0.3f, orb.y + width * 0.24f), width * 0.8f, color.copy(alpha = 0.92f))
            cloud(path, Offset((orb.x + size.width * 0.55f).mod(size.width), base), width * 0.6f, color.copy(alpha = 0.7f))
        } else listOf(0.08f to 0.1f, 0.38f to -0.06f, 0.66f to 0.08f, 0.96f to -0.04f).forEachIndexed { i, (x, y) ->
            cloud(path, Offset(size.width * x, base + room * y), width * (1.05f - 0.12f * (i % 2)), color.copy(alpha = if (i % 2 == 0) 0.95f else 0.75f))
        }
    }
    val fall = top + room * 0.52f
    val depth = size.height - fall
    if (heavy) for (i in 0 until 34) {
        val start = Offset(size.width * ((i * 0.7549f) % 1f), fall + depth * 0.6f * ((i * 0.5698f) % 1f))
        drawLine(
            if (night) Color(0xFFB9C4EC).copy(alpha = 0.55f) else Color(0xFF5E6A9C).copy(alpha = 0.6f),
            start, start + Offset(-4.dp.toPx(), 13.dp.toPx()), 1.6.dp.toPx(), StrokeCap.Round,
        )
    }
    if (mood == SkyMood.SNOW) for (i in 0 until 40) drawCircle(
        Color.White.copy(alpha = if (night) 0.75f else 0.95f), (1.6f + 0.7f * (i % 3)).dp.toPx(),
        Offset(size.width * ((i * 0.7549f) % 1f), fall + depth * 0.65f * ((i * 0.5698f) % 1f)),
    )
    if (mood == SkyMood.STORM) {
        val unit = room * 0.075f
        val tip = Offset(size.width * 0.68f, top + room * 0.56f)
        path.rewind()
        listOf(1f to 0f, -1.2f to 3.4f, 0.2f to 3.4f, -0.8f to 6.4f, 2.2f to 2.4f, 0.8f to 2.4f, 2f to 0f).forEachIndexed { i, (x, y) ->
            if (i == 0) path.moveTo(tip.x + x * unit, tip.y + y * unit) else path.lineTo(tip.x + x * unit, tip.y + y * unit)
        }
        path.close()
        drawPath(path, Color(0xFFFFD36B))
    }
}

/** Un nuage à base plate, [center] au milieu de sa base. */
private fun DrawScope.cloud(path: Path, center: Offset, width: Float, color: Color) {
    path.rewind()
    // Un seul tracé : les ronds qui se recouvrent ne foncent pas la couleur.
    listOf(Triple(-0.3f, 0.13f, 0.13f), Triple(-0.08f, 0.22f, 0.2f), Triple(0.17f, 0.17f, 0.16f), Triple(0.36f, 0.1f, 0.1f)).forEach { (x, y, r) ->
        path.addOval(Rect(center + Offset(x * width, -y * width), r * width))
    }
    path.addRoundRect(
        RoundRect(center.x - 0.46f * width, center.y - 0.17f * width, center.x + 0.47f * width, center.y, CornerRadius(0.085f * width)),
    )
    drawPath(path, color)
}

private fun DrawScope.moon(center: Offset, radius: Float, alpha: Float = 1f) {
    fun disc(at: Offset, r: Float) = Path().apply { addOval(Rect(at, r)) }
    val crescent = Path.combine(
        PathOperation.Difference, disc(center, radius), disc(center + Offset(radius * 0.45f, -radius * 0.2f), radius * 0.86f),
    )
    drawPath(crescent, Color(0xFFFFF1D0), alpha)
}

/** La même couleur sous la lune : plus sombre, et tirée vers le bleu-violet. */
internal fun Color.byNight() = Color(red * 0.34f, green * 0.26f, blue * 0.48f)

/** Un coin de paysage, aux couleurs propres à une app. [colors] : ciel, soleil, puis trois reliefs, déjà assombris si [night]. */
@Composable
internal fun RidgeTile(colors: List<Color>, seed: Float, night: Boolean, modifier: Modifier = Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        drawRect(colors[0])
        val orb = Offset(size.width * (0.72f + 0.05f * seed), size.height * 0.34f)
        if (night) moon(orb, 20.dp.toPx()) else drawCircle(colors[1], 28.dp.toPx(), orb)
        clipRect {
            for (i in 0..2) ridge(path, size.height * (0.55f + 0.11f * i), (15 - 4 * i).dp, i * 1.7f + seed * 2.1f, colors[2 + i])
        }
    }
}

/** Trois galets empilés, l'image du thème Galets. */
@Composable
internal fun PebblePile(modifier: Modifier = Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        // Largeur, hauteur, décalage et centre de chaque pierre, en parts de la hauteur totale.
        val stones = listOf(
            floatArrayOf(0.52f, 0.27f, 0.02f, 0.14f), floatArrayOf(0.95f, 0.35f, 0.08f, 0.43f), floatArrayOf(1.4f, 0.40f, -0.03f, 0.79f),
        )
        stones.forEachIndexed { i, (width, height, shift, middle) ->
            path.rewind()
            for (step in 0 until 72) {
                val angle = step * 2 * PI.toFloat() / 72
                val wobble = 1 + 0.035f * sin(2 * angle + i * 2) + 0.03f * sin(3 * angle + i)
                val x = size.width / 2 + size.height * (shift + width / 2 * wobble * cos(angle))
                val y = size.height * (middle + height / 2 * wobble * sin(angle))
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, PEBBLE_COLORS[i])
        }
    }
}
