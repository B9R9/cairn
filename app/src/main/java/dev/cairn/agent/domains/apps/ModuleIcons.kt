package dev.cairn.agent.domains.apps

import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder

/** Les pictogrammes que la petite collection de Material n'a pas, sur une grille de 24. */
internal object ModuleIcons {
    val Paper = icon("Paper") {
        shape(6f, 2f, 14f, 2f, 20f, 8f, 20f, 22f, 6f, 22f); box(9f, 11f, 17f, 13f); box(9f, 15f, 17f, 17f)
    }
    val School = icon("School") {
        shape(12f, 3f, 23f, 9f, 12f, 15f, 1f, 9f); shape(5f, 13f, 12f, 17f, 19f, 13f, 19f, 17f, 12f, 21f, 5f, 17f)
    }
    val Health = icon("Health") { shape(9f, 3f, 15f, 3f, 15f, 9f, 21f, 9f, 21f, 15f, 15f, 15f, 15f, 21f, 9f, 21f, 9f, 15f, 3f, 15f, 3f, 9f, 9f, 9f) }
    val Sport = icon("Sport") {
        box(8f, 11f, 16f, 13f); box(5f, 6f, 8f, 18f); box(16f, 6f, 19f, 18f); box(2f, 9f, 4f, 15f); box(20f, 9f, 22f, 15f)
    }
    val Glass = icon("Glass") { shape(5f, 3f, 19f, 3f, 18f, 11f, 13f, 14f, 13f, 19f, 17f, 19f, 17f, 21f, 7f, 21f, 7f, 19f, 11f, 19f, 11f, 14f, 6f, 11f) }
    val Shirt = icon("Shirt") { shape(8f, 3f, 10f, 5f, 14f, 5f, 16f, 3f, 23f, 7f, 20f, 12f, 18f, 11f, 18f, 21f, 6f, 21f, 6f, 11f, 4f, 12f, 1f, 7f) }
    val Books = icon("Books") { box(4f, 4f, 8f, 20f); box(9f, 7f, 13f, 20f); shape(14f, 5f, 17f, 4f, 21f, 19f, 18f, 20f) }
    val Screen = icon("Screen") { box(2f, 4f, 22f, 18f); box(4f, 6f, 20f, 16f); box(8f, 19f, 16f, 21f) }
    val Music = icon("Music") {
        shape(9f, 3f, 20f, 3f, 20f, 7f, 11f, 7f, 11f, 17f, 9f, 17f); disc(8f, 18f, 3f); box(18f, 6f, 20f, 15f); disc(17f, 16f, 3f)
    }
    val Suitcase = icon("Suitcase") { box(2f, 7f, 22f, 20f); shape(8f, 7f, 8f, 3f, 16f, 3f, 16f, 7f, 14f, 7f, 14f, 5f, 10f, 5f, 10f, 7f) }
    val Swap = icon("Swap") {
        shape(3f, 8f, 15f, 8f, 15f, 5f, 21f, 9.5f, 15f, 14f, 15f, 11f, 3f, 11f); shape(21f, 19f, 9f, 19f, 9f, 22f, 3f, 17.5f, 9f, 13f, 9f, 16f, 21f, 16f)
    }
}

/** Pair-impair : une forme dessinée dans une autre y fait un trou. */
private fun icon(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    materialIcon("Cairn.$name") { materialPath(pathFillType = PathFillType.EvenOdd, pathBuilder = draw) }

private fun PathBuilder.shape(vararg points: Float) {
    moveTo(points[0], points[1])
    for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
    close()
}
private fun PathBuilder.box(left: Float, top: Float, right: Float, bottom: Float) = shape(left, top, right, top, right, bottom, left, bottom)
private fun PathBuilder.disc(x: Float, y: Float, radius: Float) {
    moveTo(x - radius, y)
    arcToRelative(radius, radius, 0f, true, true, 2 * radius, 0f)
    arcToRelative(radius, radius, 0f, true, true, -2 * radius, 0f)
    close()
}
