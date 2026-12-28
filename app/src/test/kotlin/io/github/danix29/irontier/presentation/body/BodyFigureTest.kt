package io.github.danix29.irontier.presentation.body

import androidx.compose.ui.geometry.Rect
import io.github.danix29.irontier.domain.model.MuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BodyFigureTest {
    @Test
    fun `every muscle can be tapped on some side`() {
        val reachable = BodyView.entries.flatMap { view -> grid().mapNotNull { (x, y) -> BodyFigure.muscleAt(view, x, y, 0f) } }

        assertEquals(MuscleGroup.entries.toSet(), reachable.toSet())
    }

    @Test
    fun `both halves of the figure answer the same`() {
        BodyView.entries.forEach { view ->
            val differences = grid().count { (x, y) ->
                BodyFigure.muscleAt(view, x, y, 0f) != BodyFigure.muscleAt(view, BodyFigure.WIDTH - x, y, 0f)
            }
            assertTrue("$view: $differences differences", differences < grid().count() / 50) // Rounding at the edges.
        }
    }

    @Test
    fun `a finger that misses by little still selects the closest muscle`() {
        val calf = BodyFigure.muscles(BodyView.BACK).getValue(MuscleGroup.CALVES).getBounds()
        val justOutside = calf.right + 3f

        assertNull(BodyFigure.muscleAt(BodyView.BACK, justOutside, calf.center.y, tolerance = 0f))
        assertEquals(MuscleGroup.CALVES, BodyFigure.muscleAt(BodyView.BACK, justOutside, calf.center.y, tolerance = 14f))
    }

    @Test
    fun `tapping far from the figure selects nothing`() {
        assertNull(BodyFigure.muscleAt(BodyView.FRONT, 2f, 2f, tolerance = 14f))
    }

    @Test
    fun `muscles stay inside the canvas`() {
        val canvas = Rect(0f, 0f, BodyFigure.WIDTH, BodyFigure.HEIGHT)
        BodyView.entries.flatMap { BodyFigure.muscles(it).entries }.forEach { (muscle, path) ->
            val bounds = path.getBounds()
            assertTrue("$muscle $bounds", canvas.contains(bounds.topLeft) && canvas.contains(bounds.bottomRight))
        }
    }

    private fun grid() = (1 until 100).flatMap { x -> (1 until 230).map { y -> x * 2f to y * 2f } }
}
