package io.github.danix29.irontier.presentation.motion

import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChalkCloudTest {
    private val cloud = ChalkCloud(Random(7))

    @Test
    fun `it settles by itself in about a second`() {
        assertTrue(cloud.isSettled)
        cloud.burst(100f, 100f, count = 60)
        assertFalse(cloud.isSettled)

        repeat(75) { cloud.step(1 / 60f) }

        assertTrue(cloud.isSettled)
    }

    @Test
    fun `it spreads and fades`() {
        cloud.burst(100f, 100f, count = 60, isRing = true)
        repeat(6) { cloud.step(1 / 60f) }
        val near = cloud.grains.sumOf { it.opacity.toDouble() }
        assertTrue(cloud.grains.any { it.x < 90 } && cloud.grains.any { it.x > 110 })

        repeat(12) { cloud.step(1 / 60f) }

        assertTrue(cloud.grains.sumOf { it.opacity.toDouble() } < near)
    }

    @Test
    fun `many bursts at once do not pile up without limit`() {
        repeat(50) { cloud.burst(0f, 0f, count = 100) }
        assertEquals(ChalkCloud.MAX_GRAINS, cloud.grains.size)
    }

    @Test
    fun `a long pause between frames does not throw the grains away`() {
        cloud.burst(100f, 100f, count = 30)
        cloud.step(5f)
        assertTrue(cloud.grains.all { it.x in 60f..140f && it.y in 60f..140f })
    }
}
