package io.github.danix29.irontier.presentation.motion

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.body.GemMaterial
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

class RankUpSceneTest {
    private val scene = RankUpScene.of(MuscleGroup.CHEST, Tier.PLATINUM, Tier.DIAMOND)
    private val corners = FloatArray(scene.cut.size * 6)
    private val colors = IntArray(scene.cut.size * 3)

    private fun opacities() = colors.map { it ushr 24 }

    @ParameterizedTest
    @EnumSource(MuscleGroup::class)
    fun `every muscle has its scene, inside the figure`(muscle: MuscleGroup) {
        val scene = RankUpScene.of(muscle, Tier.UNRANKED, Tier.BRONZE)
        assertTrue(scene.left < scene.right && scene.top < scene.bottom)
        assertTrue(scene.left >= 0 && scene.right <= 200 && scene.top >= 0 && scene.bottom <= 460)
        assertEquals(200f, scene.left + scene.right, 0.1f, "both halves")
    }

    @ParameterizedTest
    @CsvSource(
        "LATS, false", "TRAPS, false", "TRICEPS, false", "CALVES, false", "GLUTES, false",
        "CHEST, true", "QUADS, true", "CORE, true",
    )
    fun `it is seen from the side that shows more of the muscle`(muscle: MuscleGroup, isFront: Boolean) {
        assertEquals(isFront, RankUpScene.of(muscle, Tier.UNRANKED, Tier.BRONZE).isFront)
    }

    @Test
    fun `it cracks little by little before breaking`() {
        fun cracked(time: Float) = (0 until scene.cut.size).count { scene.isCracked(it, time) }
        assertEquals(0, cracked(0f))
        assertTrue(cracked(0.5f) in 1 until cracked(RankUpScene.BREAK))
    }

    @Test
    fun `the old gem flies away and disappears`() {
        scene.shards(RankUpScene.BREAK + 0.01f, corners, colors)
        assertTrue(opacities().all { it > 240 })
        assertEquals(0xFF000000.toInt() or GemMaterial.of(Tier.PLATINUM).shade(scene.cut, 0), colors[0] or 0xFF000000.toInt())

        scene.shards(RankUpScene.CARVED, corners, colors)
        assertTrue(opacities().all { it == 0 })
    }

    @Test
    fun `the new gem ends exactly in its place and with its color`() {
        scene.facets(RankUpScene.BREAK, corners, colors)
        assertTrue(opacities().all { it == 0 })

        scene.facets(RankUpScene.CARVED, corners, colors)

        assertArrayEquals(scene.cut.corners, corners, 0.01f)
        val material = GemMaterial.of(Tier.DIAMOND)
        assertEquals(List(scene.cut.size) { 0xFF000000.toInt() or material.shade(scene.cut, it) }, List(scene.cut.size) { colors[it * 3] })
    }
}
