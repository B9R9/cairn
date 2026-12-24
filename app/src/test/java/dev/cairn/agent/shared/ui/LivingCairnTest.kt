package dev.cairn.agent.shared.ui

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LivingCairnTest {
    @Test fun `la voix eclaire les courbes`() {
        fun total(voice: Float) = (0 until CONTOURS).sumOf { contourLight(it, 1f, 1f, voice).toDouble() }

        assertTrue(total(0.9f) > total(0f))
        for (step in 0 until 200) for (contour in 0 until CONTOURS) {
            assertTrue(contourLight(contour, step / 7f, 1f, 1f) in 0f..1f)
        }
    }

    @Test fun `micro coupe, les courbes ont toutes le meme eclat`() {
        assertEquals(setOf(0.25f), (0 until CONTOURS).map { contourLight(it, 3f, 0f, 0f) }.toSet())
    }

    @Test fun `les courbes restent dans le cadre et ne se croisent pas`() {
        for (step in 0 until 120) for (contour in 0 until CONTOURS) {
            val time = step * 0.7f
            val center = contourPoint(contour, null, time, 1f, 1f)
            for (turn in 0 until 36) {
                val angle = turn * PI.toFloat() / 18
                val point = contourPoint(contour, angle, time, 1f, 1f)
                assertTrue(point.x in -1f..1f && point.y in -1f..1f)
                if (contour == 0) continue
                // La courbe intérieure, vue du centre de celle-ci, reste en deçà dans la même direction.
                val inner = contourPoint(contour - 1, angle, time, 1f, 1f) - center
                val direction = kotlin.math.atan2(inner.y, inner.x)
                val outer = contourPoint(contour, direction, time, 1f, 1f) - center
                assertTrue("croisement à $time, courbe $contour", inner.getDistance() < outer.getDistance())
            }
        }
    }
}
