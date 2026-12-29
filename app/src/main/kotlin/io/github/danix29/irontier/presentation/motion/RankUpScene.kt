package io.github.danix29.irontier.presentation.motion

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.body.BodyPaths
import io.github.danix29.irontier.presentation.body.GemCut
import io.github.danix29.irontier.presentation.body.GemMaterial
import io.github.danix29.irontier.presentation.body.contours
import io.github.danix29.irontier.presentation.body.mix
import io.github.danix29.irontier.presentation.body.noise
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A gem that cracks, breaks and is carved again in its new tier. Every moment is worked out from its time in seconds, so
 * it can be skipped to the end. Plain Kotlin, shared with the web app. Coordinates are figure units.
 */
internal class RankUpScene private constructor(
    val isFront: Boolean,
    val paths: List<String>,
    val old: GemMaterial,
    val new: GemMaterial,
    val left: Float,
    val top: Float,
    val bottom: Float,
) {
    val right: Float = FIGURE_WIDTH - left
    val cut: GemCut = GemCut.of(paths, FIGURE_WIDTH)

    /** Whether the line of light of a facet already shows. */
    fun isCracked(facet: Int, time: Float): Boolean = noise(facet, 41) < cracks(time) * 0.75f

    fun cracks(time: Float): Float = ((time - 0.25f) / 0.5f).coerceIn(0f, 1f)

    /** The pieces of the old gem, flying away. */
    fun shards(time: Float, corners: FloatArray, colors: IntArray) {
        val t = max(0f, time - BREAK)
        val opacity = ((1 - t / FLIGHT).coerceIn(0f, 1f) * 255).toInt() shl 24
        for (facet in 0 until cut.size) {
            val angle = atan2(centerY(facet) - (top + bottom) / 2, centerX(facet) - FIGURE_WIDTH / 2) + noise(facet, 31) - 0.5f
            place(
                facet, corners,
                dx = cos(angle) * (50 + noise(facet, 32) * 110) * t,
                dy = (sin(angle) * (50 + noise(facet, 33) * 110) - 30) * t + 90 * t * t,
                turn = (noise(facet, 34) - 0.5f) * 9 * t,
                scale = 1 - 0.7f * t,
            )
            colors.fill(opacity or old.shade(cut, facet), facet * 3, facet * 3 + 3)
        }
    }

    /** The facets of the new gem, that fall into place one by one, white hot at first. */
    fun facets(time: Float, corners: FloatArray, colors: IntArray) {
        for (facet in 0 until cut.size) {
            val t = ((time - BREAK - 0.12f - 0.4f * noise(facet, 51)) / 0.34f).coerceIn(0f, 1f)
            place(facet, corners, 0f, 0f, turn = (1 - t) * 1.6f, scale = overshoot(t))
            val color = if (t == 0f) 0 else OPAQUE or mix(0xFFFFFF, new.shade(cut, facet), t)
            colors.fill(color, facet * 3, facet * 3 + 3)
        }
    }

    private fun centerX(facet: Int) = (cut.corners[facet * 6] + cut.corners[facet * 6 + 2] + cut.corners[facet * 6 + 4]) / 3

    private fun centerY(facet: Int) = (cut.corners[facet * 6 + 1] + cut.corners[facet * 6 + 3] + cut.corners[facet * 6 + 5]) / 3

    private fun place(facet: Int, corners: FloatArray, dx: Float, dy: Float, turn: Float, scale: Float) {
        val x = centerX(facet)
        val y = centerY(facet)
        val cos = cos(turn) * scale
        val sin = sin(turn) * scale
        for (i in facet * 6 until facet * 6 + 6 step 2) {
            val fromX = cut.corners[i] - x
            val fromY = cut.corners[i + 1] - y
            corners[i] = x + dx + fromX * cos - fromY * sin
            corners[i + 1] = y + dy + fromX * sin + fromY * cos
        }
    }

    companion object {
        /** When the old gem breaks. */
        const val BREAK = 0.75f

        /** When nothing is left of the old gem and the new one is whole. */
        const val CARVED = 1.65f
        const val END = 2.5f
        private const val FLIGHT = CARVED - BREAK
        private const val FIGURE_WIDTH = 200f
        private const val OPAQUE = 0xFF shl 24

        fun of(muscle: MuscleGroup, from: Tier, to: Tier): RankUpScene {
            fun paths(side: List<Pair<MuscleGroup, String>>) = side.filter { it.first == muscle }.map { it.second }
            val front = paths(BodyPaths.front)
            val back = paths(BodyPaths.back)
            // Some muscles show on both sides, but only as a sliver on one of them.
            val isFront = area(front) >= area(back)
            val paths = if (isFront) front else back
            val points = paths.flatMap(::contours).flatten()
            return RankUpScene(
                isFront = isFront,
                paths = paths,
                old = GemMaterial.of(from),
                new = GemMaterial.of(to),
                left = min(points.minOf { it.x }, FIGURE_WIDTH - points.maxOf { it.x }),
                top = points.minOf { it.y },
                bottom = points.maxOf { it.y },
            )
        }

        private fun area(paths: List<String>): Float = paths.flatMap(::contours).sumOf { line ->
            abs(line.indices.sumOf { i ->
                val next = line[(i + 1) % line.size]
                (line[i].x * next.y - next.x * line[i].y).toDouble()
            })
        }.toFloat() / 2

        /** How far the gem trembles: more and more until it breaks, and then it calms down. */
        fun shake(time: Float): Float =
            if (time < BREAK) (time / BREAK).let { it * it } * 7 else max(0f, 10 * (1 - (time - BREAK) / 0.25f))

        /** From 0 to 1, how much the light of the blow has spread. */
        fun halo(time: Float): Float = ((time - BREAK) / 0.9f).coerceIn(0f, 1f)

        /** Where the band of light that crosses the finished gem is, from 0 to 1. */
        fun sweep(time: Float): Float = ((time - BREAK - 0.85f) / 0.6f).coerceIn(0f, 1f)

        private fun overshoot(t: Float): Float = (t - 1).let { 1 + 2.2f * it * it * it + 1.2f * it * it }
    }
}
