package io.github.danix29.irontier.presentation.body

import io.github.danix29.irontier.domain.tier.Tier
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GemCutTest {
    private val cuts = (BodyPaths.front + BodyPaths.back).map { (muscle, path) -> muscle to GemCut.of(listOf(path), 200f) }

    private fun GemCut.contains(x: Float, y: Float) = (0 until size).any { facet ->
        val c = corners.copyOfRange(facet * 6, facet * 6 + 6)
        fun side(a: Int, b: Int) = (c[b] - c[a]) * (y - c[a + 1]) - (c[b + 1] - c[a + 1]) * (x - c[a])
        val sides = listOf(side(0, 2), side(2, 4), side(4, 0))
        sides.all { it >= -0.5f } || sides.all { it <= 0.5f }
    }

    @Test
    fun `lines and curves become a closed contour`() {
        val (shape) = contours("M0,0 L10,0 C10,5 10,5 10,10 L0,10 Z")

        assertEquals(1 + 1 + 6 + 1, shape.size)
        assertEquals(10f, shape[7].y)
        assertEquals(5f, shape[4].y, 0.01f)
    }

    @Test
    fun `every muscle has a sensible number of facets on both sides`() {
        cuts.forEach { (muscle, cut) ->
            assertEquals(2, cut.stones.size, "$muscle")
            assertEquals(200f, cut.stones.sumOf { it.x.toDouble() }.toFloat(), 0.1f, "$muscle")
            assertTrue(cut.size in 24..120, "$muscle ${cut.size}")
            assertEquals(cut.size * 6, cut.corners.size)
        }
    }

    @Test
    fun `a whole shape is cut once`() {
        val cut = GemCut.of(listOf("M20,2 L34,9 L38,22 L28,37 L12,37 L2,22 L6,9 Z"), mirrorWidth = null)

        assertEquals(1, cut.stones.size)
        assertTrue(cut.size <= 60, "${cut.size}")
    }

    @Test
    fun `the shader has room for every piece of a muscle`() = listOf(BodyPaths.front, BodyPaths.back).forEach { side ->
        side.groupBy({ it.first }, { it.second }).forEach { (muscle, paths) ->
            assertTrue(GemCut.of(paths, 200f).stones.size <= MAX_STONES, "$muscle")
        }
    }

    @Test
    fun `facets face the viewer`() = cuts.forEach { (muscle, cut) ->
        cut.normals.toList().chunked(3).forEach { (x, y, z) ->
            assertTrue(z > 0, "$muscle")
            assertEquals(1f, sqrt(x * x + y * y + z * z), 0.001f)
        }
    }

    @Test
    fun `facets cover almost the whole muscle`() {
        (BodyPaths.front + BodyPaths.back).forEach { (muscle, path) ->
            val cut = GemCut.of(listOf(path), 200f)
            val shape = contours(path)
            val points = (0..200).flatMap { x -> (0..230).map { Point(x.toFloat(), it * 2f) } }.filter { p -> shape.any { inside(it, p) } }
            val covered = points.count { cut.contains(it.x, it.y) }
            assertTrue(covered >= points.size * 0.85, "$muscle $covered of ${points.size}")
        }
    }

    private fun inside(contour: List<Point>, p: Point) = contour.indices.count { i ->
        val a = contour[i]
        val b = contour[(i + 1) % contour.size]
        (a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x
    } % 2 == 1

    @Test
    fun `the same shape always gives the same gem`() {
        val path = BodyPaths.front.first().second

        assertArrayEquals(GemCut.of(listOf(path), 200f).corners, GemCut.of(listOf(path), 200f).corners)
    }

    private fun average(material: GemMaterial): Triple<Int, Int, Int> {
        val colors = cuts.flatMap { (_, cut) -> (0 until cut.size).map { material.shade(cut, it) } }
        fun channel(shift: Int) = colors.map { (it shr shift) and 0xFF }.average().toInt()
        return Triple(channel(16), channel(8), channel(0))
    }

    private fun distance(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>) =
        hypot(hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble()), (a.third - b.third).toDouble())

    @Test
    fun `no two tiers can be mistaken for each other`() {
        val averages = Tier.entries.associateWith { average(GemMaterial.of(it)) }

        averages.forEach { (a, colorA) ->
            averages.filterKeys { it > a }.forEach { (b, colorB) ->
                assertTrue(distance(colorA, colorB) > 45, "$a $colorA and $b $colorB: ${distance(colorA, colorB)}")
            }
        }
    }

    @Test
    fun `data colors keep their value on average`() = listOf(0xF0563C, 0xE9A93C, 0x3E9C86).forEach { color ->
        val shown = average(GemMaterial.plain(color))

        assertTrue(distance(shown, Triple(color shr 16, (color shr 8) and 0xFF, color and 0xFF)) < 45, "$shown")
    }

    @Test
    fun `mixing goes from one color to the other`() {
        assertEquals(0x102030, mix(0x102030, 0xFFFFFF, -1f))
        assertEquals(0xFFFFFF, mix(0x102030, 0xFFFFFF, 2f))
        assertEquals(0x808080, mix(0x000000, 0xFFFFFF, 0.5f))
        assertTrue(abs(noise(3, 4) - noise(3, 4)) == 0f && noise(3, 4) in 0f..1f)
    }
}
