package dev.cairn.agent.shared.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import java.util.concurrent.ConcurrentHashMap

/** Les couleurs d'un dessin, de la plus foncée à la plus claire, et deux accents. */
internal class Inks(val dark: Color, val mid: Color, val light: Color, val paper: Color, val coral: Color, val gold: Color)

/** Un dessin fait de formes simples, dans un carré. Aucune image n'est embarquée : l'app ne grossit pas. */
@Composable
internal fun Drawing(inks: Inks, modifier: Modifier = Modifier, draw: Pen.() -> Unit) =
    Canvas(modifier.aspectRatio(1f)) { scale(size.minDimension / 100f, Offset.Zero) { Pen(this, inks).draw() } }

/** Dessine sur une grille de 100 sur 100 ; le sol est à 92. */
internal class Pen(private val scope: DrawScope, val inks: Inks) {
    val dark get() = inks.dark
    val mid get() = inks.mid
    val light get() = inks.light
    val paper get() = inks.paper
    val coral get() = inks.coral
    val gold get() = inks.gold

    fun box(x: Float, y: Float, w: Float, h: Float, color: Color, round: Float = 0f) =
        scope.drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(round))
    fun dot(x: Float, y: Float, r: Float, color: Color, ry: Float = r) = scope.drawOval(color, Offset(x - r, y - ry), Size(2 * r, 2 * ry))
    fun fill(data: String, color: Color) = scope.drawPath(PATHS.getOrPut(data) { PathParser().parsePathString(data).toPath() }, color)
    fun line(data: String, color: Color, width: Float = 3f) =
        scope.drawPath(PATHS.getOrPut(data) { PathParser().parsePathString(data).toPath() }, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    fun heart(x: Float, y: Float, s: Float, color: Color) =
        fill("M$x ${y + s} C${x - 1.7f * s} ${y - 0.1f * s} ${x - 0.9f * s} ${y - 1.2f * s} $x ${y - 0.4f * s} C${x + 0.9f * s} ${y - 1.2f * s} ${x + 1.7f * s} ${y - 0.1f * s} $x ${y + s} Z", color)
    fun house(x: Float, y: Float, s: Float, wall: Color, roof: Color, door: Color) {
        box(x + 0.12f * s, y + 0.42f * s, 0.76f * s, 0.58f * s, wall, 0.04f * s)
        fill("M$x ${y + 0.48f * s} L${x + 0.5f * s} $y L${x + s} ${y + 0.48f * s} Z", roof)
        box(x + 0.4f * s, y + 0.66f * s, 0.2f * s, 0.34f * s, door, 0.04f * s)
    }

    private companion object { val PATHS = ConcurrentHashMap<String, Path>() }
}
