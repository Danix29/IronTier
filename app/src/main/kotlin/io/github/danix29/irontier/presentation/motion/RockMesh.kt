package io.github.danix29.irontier.presentation.motion

import io.github.danix29.irontier.presentation.body.noise
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The rock behind every screen: triangles that face different ways, so a moving light finds a different vein each time.
 * Plain Kotlin with no Android types, because the web app has the same rock.
 *
 * @property corners six numbers per triangle: x and y of its three corners.
 * @property reach how far the light gets. Beyond it everything stays black, with the pixels off.
 */
internal class RockMesh private constructor(val corners: FloatArray, private val slopes: FloatArray, val reach: Float) {
    val size: Int get() = slopes.size / 2

    /** @param colors filled with one ARGB color per corner, for a light at [x], [y] with the color [rgb]. */
    fun paint(x: Float, y: Float, rgb: Int, colors: IntArray) {
        val strength = strengthOf(rgb) * 255
        for (triangle in 0 until size) {
            val i = triangle * 6
            val dx = x - (corners[i] + corners[i + 2] + corners[i + 4]) / 3
            val dy = y - (corners[i + 1] + corners[i + 3] + corners[i + 5]) / 3
            val distance = hypot(dx, dy)
            val near = max(0f, 1 - distance / reach)
            val facing = slopes[triangle * 2] * dx + slopes[triangle * 2 + 1] * dy
            val lit = near * (AMBIENT + facing / (distance + SOFTNESS)).coerceIn(0f, 1f)
            val color = ((lit * lit * strength + 0.5f).toInt() shl 24) or rgb
            colors.fill(color, triangle * 3, triangle * 3 + 3)
        }
    }

    companion object {
        const val MAX_OPACITY = 128
        const val EDGE_OPACITY = 0.08f

        /** Brightness of the best lit triangle, whatever its color: the smallest text still reads well over it. */
        private const val MAX_LUMINANCE = 0.041f
        private const val AMBIENT = 0.35f
        private const val SOFTNESS = 60f
        private const val SLOPE = 1.7f
        private const val JITTER = 0.75f
        private const val REACH = 0.62f

        /** @param width of the screen, like [height], in density-independent pixels. */
        fun of(width: Float, height: Float): RockMesh {
            val cell = max(74f, min(width / 5, 120f))
            val columns = ceil(width / cell).toInt() + 2
            val rows = ceil(height / cell).toInt() + 2
            fun x(column: Int, row: Int) = (column - 0.7f + (noise(row * 97 + column, 11) - 0.5f) * JITTER) * cell
            fun y(column: Int, row: Int) = (row - 0.7f + (noise(row * 97 + column, 12) - 0.5f) * JITTER) * cell
            val corners = mutableListOf<Float>()
            for (row in 0 until rows) for (column in 0 until columns) {
                val a = column to row
                val b = column + 1 to row
                val c = column to row + 1
                val d = column + 1 to row + 1
                val halves = if (noise(row * columns + column, 5) > 0.5f) listOf(a, b, c, b, d, c) else listOf(a, b, d, a, d, c)
                halves.forEach { (i, j) -> corners += listOf(x(i, j), y(i, j)) }
            }
            val slopes = FloatArray(corners.size / 3) { (noise(it / 2, 21 + it % 2) - 0.5f) * SLOPE }
            return RockMesh(corners.toFloatArray(), slopes, max(width, height) * REACH)
        }

        /** Opacity over black at which [rgb] gets as bright as allowed. */
        private fun strengthOf(rgb: Int): Float {
            fun linear(shift: Int) = (((rgb shr shift) and 0xFF) / 255f).pow(2.2f)
            val luminance = 0.2126f * linear(16) + 0.7152f * linear(8) + 0.0722f * linear(0)
            return min(MAX_OPACITY / 255f, (MAX_LUMINANCE / max(luminance, 0.001f)).pow(1 / 2.2f))
        }
    }
}
