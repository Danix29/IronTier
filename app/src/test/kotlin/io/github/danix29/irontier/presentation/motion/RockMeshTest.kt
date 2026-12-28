package io.github.danix29.irontier.presentation.motion

import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class RockMeshTest {
    private val mesh = RockMesh.of(384f, 823f)
    private val colors = IntArray(mesh.size * 3)

    private fun opacities(x: Float, y: Float): List<Int> {
        mesh.paint(x, y, 0x45C7B4, colors)
        return List(mesh.size) { colors[it * 3] ushr 24 }
    }

    @Test
    fun `covers the whole screen`() {
        val xs = mesh.corners.filterIndexed { index, _ -> index % 2 == 0 }
        val ys = mesh.corners.filterIndexed { index, _ -> index % 2 == 1 }
        assertTrue(xs.min() <= 0 && xs.max() >= 384 && ys.min() <= 0 && ys.max() >= 823)
        assertEquals(mesh.size * 6, mesh.corners.size)
    }

    @Test
    fun `stays dark enough to read over it, and black far from the light`() {
        val opacities = opacities(300f, 180f)
        assertTrue(opacities.max() in 1..RockMesh.MAX_OPACITY)
        assertTrue(opacities.count { it == 0 } > mesh.size / 5, "most of an AMOLED screen has to stay off")
        assertTrue(colors.all { it and 0xFFFFFF == 0x45C7B4 })
    }

    @Test
    fun `the same light gives the same rock, and another one a different rock`() {
        val here = opacities(300f, 180f)
        assertEquals(here, opacities(300f, 180f))
        assertTrue(here != opacities(40f, 700f))
        assertArrayEquals(mesh.corners, RockMesh.of(384f, 823f).corners)
    }

    @ParameterizedTest
    @EnumSource(Tier::class)
    fun `the smallest text reads well over the best lit rock of any tier`(tier: Tier) {
        var lightest = 0f
        for (y in 0..823 step 20) for (x in 0..384 step 20) {
            mesh.paint(x.toFloat(), y.toFloat(), tier.color.toArgb() and 0xFFFFFF, colors)
            val edge = tier.color.copy(alpha = RockMesh.EDGE_OPACITY)
            lightest = maxOf(lightest, colors.maxOf { edge.compositeOver(Color(it).compositeOver(Color.Black)).luminance() })
        }
        val contrast = (IronColors.ChalkMuted.luminance() + 0.05f) / (lightest + 0.05f)
        assertTrue(contrast >= 4.5f, "contrast $contrast")
    }
}
