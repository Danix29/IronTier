package io.github.danix29.irontier.presentation.body

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Cuts a shape like a gemstone: a crown of slanted facets around a flatter table.
 *
 * Plain Kotlin with no Android types, because the web app draws the same facets.
 *
 * @property corners six numbers per facet: x and y of its three corners.
 * @property normals three numbers per facet: the direction it faces, with z towards the viewer.
 */
internal class GemCut(val corners: FloatArray, val normals: FloatArray, val stones: List<Stone>) {
    /** Where one stone of the shape is. The left and right halves of a muscle are separate stones. */
    class Stone(val x: Float, val y: Float, val radius: Float)

    val size: Int get() = normals.size / 3

    companion object {
        /**
         * @param paths SVG data limited to absolute M, C, L and Z.
         * @param mirrorWidth width of the figure when the paths are only its left half; null for a whole shape.
         */
        fun of(paths: List<String>, mirrorWidth: Float?): GemCut {
            val corners = mutableListOf<Float>()
            val normals = mutableListOf<Float>()
            val stones = mutableListOf<Stone>()
            paths.flatMap(::contours).forEach { half ->
                stones += cut(half, corners, normals)
                if (mirrorWidth != null) stones += cut(half.map { Point(mirrorWidth - it.x, it.y) }, corners, normals)
            }
            return GemCut(corners.toFloatArray(), normals.toFloatArray(), stones)
        }

        private fun cut(contour: List<Point>, corners: MutableList<Float>, normals: MutableList<Float>): Stone {
            val spine = Spine.of(contour)
            val perimeter = contour.indices.sumOf { contour[it].distanceTo(contour[(it + 1) % contour.size]).toDouble() }.toFloat()
            val sides = (perimeter / SIDE_LENGTH).toInt().coerceIn(MIN_SIDES, MAX_SIDES)
            val height = spine.thickness * HEIGHT

            // The rim goes slightly beyond the shape, which is clipped when drawn, so no corner is left bare.
            val rim = resample(contour, sides, offset = 0f).map { spine.scaled(it, RIM, 0f) }
            val table = resample(contour, sides, offset = 0.5f).mapIndexed { index, point ->
                spine.scaled(point, TABLE + (noise(index, sides) - 0.5f) * WOBBLE, height)
            }
            val ridge = table.mapIndexed { index, point ->
                spine.scaled(point, 0f, height * (RIDGE + noise(index, sides + 7) * WOBBLE))
            }
            repeat(sides) { i ->
                val next = (i + 1) % sides
                listOf(
                    Triple(rim[i], rim[next], table[i]),
                    Triple(rim[next], table[next], table[i]),
                    Triple(table[i], table[next], ridge[i]),
                    Triple(table[next], ridge[next], ridge[i]),
                ).forEach { (a, b, c) -> addFacet(a, b, c, corners, normals) }
            }
            return Stone(spine.center.x, spine.center.y, spine.radius)
        }

        private fun addFacet(a: Point, b: Point, c: Point, corners: MutableList<Float>, normals: MutableList<Float>) {
            val ux = b.x - a.x
            val uy = b.y - a.y
            val uz = b.z - a.z
            val vx = c.x - a.x
            val vy = c.y - a.y
            val vz = c.z - a.z
            var x = uy * vz - uz * vy
            var y = uz * vx - ux * vz
            var z = ux * vy - uy * vx
            val length = sqrt(x * x + y * y + z * z)
            if (abs(z) < FLAT || length < FLAT) return // Seen edge-on, or two corners in the same place.
            val sign = if (z < 0) -1 else 1
            x *= sign / length
            y *= sign / length
            z *= sign / length
            listOf(a, b, c).forEach { corners += listOf(it.x, it.y) }
            normals += listOf(x, y, z)
        }

        /** Points at equal distances along the closed line. */
        private fun resample(contour: List<Point>, count: Int, offset: Float): List<Point> {
            val lengths = contour.indices.map { contour[it].distanceTo(contour[(it + 1) % contour.size]) }
            val step = lengths.sum() / count
            var segment = 0
            var start = 0f
            return List(count) { index ->
                val target = (index + offset) * step
                while (segment < lengths.lastIndex && start + lengths[segment] < target) start += lengths[segment++]
                val part = if (lengths[segment] == 0f) 0f else ((target - start) / lengths[segment]).coerceIn(0f, 1f)
                contour[segment].towards(contour[(segment + 1) % contour.size], part)
            }
        }

        private const val SIDE_LENGTH = 11f
        private const val MIN_SIDES = 6
        private const val MAX_SIDES = 15
        private const val HEIGHT = 0.85f
        private const val RIM = 1.3f
        private const val TABLE = 0.52f
        private const val RIDGE = 1.12f
        private const val WOBBLE = 0.16f
        private const val FLAT = 0.02f
    }

    /** The line an elongated stone is cut along; a round one has it almost as a point. */
    private class Spine(val center: Point, val dx: Float, val dy: Float, val half: Float, val thickness: Float, val radius: Float) {
        fun scaled(point: Point, scale: Float, z: Float): Point {
            val along = ((point.x - center.x) * dx + (point.y - center.y) * dy).coerceIn(-half, half)
            val x = center.x + dx * along
            val y = center.y + dy * along
            return Point(x + (point.x - x) * scale, y + (point.y - y) * scale, z)
        }

        companion object {
            /** Along the main direction of the shape, from its second moments. */
            fun of(contour: List<Point>): Spine {
                val points = resample(contour, SAMPLES, 0f)
                val center = Point(points.sumOf { it.x.toDouble() }.toFloat() / SAMPLES, points.sumOf { it.y.toDouble() }.toFloat() / SAMPLES)
                var xx = 0f
                var yy = 0f
                var xy = 0f
                points.forEach {
                    xx += (it.x - center.x) * (it.x - center.x)
                    yy += (it.y - center.y) * (it.y - center.y)
                    xy += (it.x - center.x) * (it.y - center.y)
                }
                val angle = 0.5f * atan2(2 * xy, xx - yy)
                val dx = cos(angle)
                val dy = sin(angle)
                val length = points.maxOf { abs((it.x - center.x) * dx + (it.y - center.y) * dy) }
                val width = points.maxOf { abs((it.y - center.y) * dx - (it.x - center.x) * dy) }
                return Spine(center, dx, dy, max(0f, length - width) * SPINE, width, length)
            }

            private const val SAMPLES = 48
            private const val SPINE = 0.85f
        }
    }
}

internal class Point(val x: Float, val y: Float, val z: Float = 0f) {
    fun distanceTo(other: Point) = hypot(other.x - x, other.y - y)

    fun towards(other: Point, part: Float) = Point(x + (other.x - x) * part, y + (other.y - y) * part)
}

/** The same value between 0 and 1 for the same facet, so a gem never changes between two drawings. */
internal fun noise(index: Int, seed: Int): Float {
    var hash = index * 374761393 + seed * 668265263
    hash = (hash xor (hash ushr 13)) * 1274126177
    return ((hash xor (hash ushr 16)) and 0xFFFF) / 65535f
}

/** The closed lines of the path, with its curves turned into short segments. */
internal fun contours(path: String): List<List<Point>> {
    val result = mutableListOf<MutableList<Point>>()
    Regex("([MCLZ])([^MCLZ]*)").findAll(path).forEach { match ->
        val numbers = Regex("-?[0-9.]+").findAll(match.groupValues[2]).map { it.value.toFloat() }.toList()
        val points = numbers.chunked(2) { (x, y) -> Point(x, y) }
        when (match.groupValues[1]) {
            "M" -> result += points.toMutableList()
            "L" -> result.last() += points
            "C" -> points.chunked(3) { (first, second, end) ->
                val line = result.last()
                val start = line.last()
                for (step in 1..CURVE_STEPS) line += curve(start, first, second, end, step / CURVE_STEPS.toFloat())
            }
        }
    }
    return result
}

private fun curve(start: Point, first: Point, second: Point, end: Point, t: Float): Point {
    val u = 1 - t
    fun at(a: Float, b: Float, c: Float, d: Float) = u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d
    return Point(at(start.x, first.x, second.x, end.x), at(start.y, first.y, second.y, end.y))
}

private const val CURVE_STEPS = 6
