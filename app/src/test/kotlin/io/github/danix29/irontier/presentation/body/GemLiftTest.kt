package io.github.danix29.irontier.presentation.body

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GemLiftTest {
    @Test
    fun `a lifted muscle neither crosses to the other half nor leaves the figure`() {
        listOf(BodyPaths.front, BodyPaths.back).forEach { side ->
            side.groupBy({ it.first }, { it.second }).forEach { (muscle, paths) ->
                val pivot = GemLift.pivot(paths, 200f)
                val lifted = paths.flatMap(::contours).flatten()
                    .map { minOf(it.x, 200 - it.x) }
                    .map { pivot.x + (it - pivot.x) * (1 + GemLift.GROWTH) }
                assertTrue(lifted.min() >= 0f && lifted.max() <= 100.1f, "$muscle goes from ${lifted.min()} to ${lifted.max()}")
            }
        }
    }
}
