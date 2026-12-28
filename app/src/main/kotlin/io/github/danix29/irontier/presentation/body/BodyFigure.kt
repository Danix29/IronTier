package io.github.danix29.irontier.presentation.body

import android.graphics.Region
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import io.github.danix29.irontier.domain.model.MuscleGroup
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.first

enum class BodyView { FRONT, BACK }

/** Geometry of the figure, parsed once. Coordinates are in figure units: [WIDTH] x [HEIGHT]. */
internal object BodyFigure {
    const val WIDTH = 200f
    const val HEIGHT = 460f

    val outline: Path = BodyPaths.OUTLINE.toSymmetricPath()
    private val front: Map<MuscleGroup, Path> = merge(BodyPaths.front)
    private val back: Map<MuscleGroup, Path> = merge(BodyPaths.back)
    private val regions: Map<BodyView, Map<MuscleGroup, Region>> by lazy {
        BodyView.entries.associateWith { view -> muscles(view).mapValues { (_, path) -> path.toRegion() } }
    }

    private val cuts: Map<BodyView, Map<MuscleGroup, GemCut>> by lazy {
        BodyView.entries.associateWith { view ->
            paths(view).mapValues { (_, paths) -> GemCut.of(paths, WIDTH) }
        }
    }

    private val pivots: Map<BodyView, Map<MuscleGroup, Offset>> by lazy {
        BodyView.entries.associateWith { view ->
            paths(view).mapValues { (_, paths) -> GemLift.pivot(paths, WIDTH).let { Offset(it.x, it.y) } }
        }
    }

    /** The point the left half of each muscle grows from when it is lifted. */
    fun pivots(view: BodyView): Map<MuscleGroup, Offset> = pivots.getValue(view)

    /** How the gem of each muscle is cut. */
    fun cuts(view: BodyView): Map<MuscleGroup, GemCut> = cuts.getValue(view)

    fun muscles(view: BodyView): Map<MuscleGroup, Path> = when (view) {
        BodyView.FRONT -> front
        BodyView.BACK -> back
    }

    /** The muscle under a point or, if there is none, the closest within [tolerance]: fingers are wider than a triceps. */
    fun muscleAt(view: BodyView, x: Float, y: Float, tolerance: Float): MuscleGroup? {
        val candidates = regions.getValue(view)
        fun at(x: Float, y: Float) = candidates.entries
            .firstOrNull { (_, region) -> region.contains((x * PRECISION).toInt(), (y * PRECISION).toInt()) }
            ?.key

        at(x, y)?.let { return it }
        for (ring in 1..RINGS) {
            val radius = tolerance * ring / RINGS
            for (step in 0 until DIRECTIONS) {
                val angle = 2 * PI.toFloat() * step / DIRECTIONS
                at(x + radius * cos(angle), y + radius * sin(angle))?.let { return it }
            }
        }
        return null
    }

    private fun paths(view: BodyView): Map<MuscleGroup, List<String>> =
        (if (view == BodyView.FRONT) BodyPaths.front else BodyPaths.back).groupBy({ it.first }, { it.second })

    private fun merge(paths: List<Pair<MuscleGroup, String>>): Map<MuscleGroup, Path> =
        paths.groupBy({ it.first }, { it.second }).mapValues { (_, parts) ->
            Path().apply { parts.forEach { addPath(it.toSymmetricPath()) } }
        }

    private fun String.toSymmetricPath(): Path {
        val half = PathParser().parsePathString(this).toPath()
        val mirrored = Path().apply {
            addPath(half)
            transform(Matrix().apply { translate(x = WIDTH); scale(x = -1f) })
        }
        return Path().apply {
            addPath(half)
            addPath(mirrored)
        }
    }

    /** Regions only store whole numbers, so they are built on an enlarged copy. */
    private fun Path.toRegion(): Region {
        val enlarged = Path().apply {
            addPath(this@toRegion)
            transform(Matrix().apply { scale(PRECISION, PRECISION) })
        }
        val clip = Region(0, 0, (WIDTH * PRECISION).toInt(), (HEIGHT * PRECISION).toInt())
        return Region().apply { setPath(enlarged.asAndroidPath(), clip) }
    }

    private const val PRECISION = 8f
    private const val RINGS = 4
    private const val DIRECTIONS = 12
}
