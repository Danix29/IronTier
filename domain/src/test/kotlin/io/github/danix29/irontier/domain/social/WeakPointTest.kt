package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.MuscleGroup.BICEPS
import io.github.danix29.irontier.domain.model.MuscleGroup.CALVES
import io.github.danix29.irontier.domain.model.MuscleGroup.CHEST
import io.github.danix29.irontier.domain.model.MuscleGroup.QUADS
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WeakPointTest {
    private fun detect(vararg members: Map<MuscleGroup, Double>) = WeakPoint.detect(members.toList())

    @Test
    fun `finds the muscle that lags most on average`() {
        val weak = detect(
            mapOf(CHEST to 0.8, QUADS to 0.6, BICEPS to 0.7),
            mapOf(CHEST to 0.6, QUADS to 0.4, BICEPS to 0.5),
        )

        assertEquals(QUADS, weak!!.muscle)
    }

    @Test
    fun `each member weighs the same however strong they are`() {
        val weak = detect(
            mapOf(CHEST to 1.10, QUADS to 1.00), // Quads slightly behind.
            mapOf(CHEST to 0.10, QUADS to 0.30), // Chest far behind, though the scores are small.
        )

        assertEquals(CHEST, weak!!.muscle)
    }

    @Test
    fun `muscles ranked by less than half of the group are unknown, not weak`() {
        val weak = detect(
            mapOf(CHEST to 0.8, QUADS to 0.6, CALVES to 0.1),
            mapOf(CHEST to 0.8, QUADS to 0.6),
            mapOf(CHEST to 0.8, QUADS to 0.6),
        )

        assertEquals(QUADS, weak!!.muscle)
    }

    @Test
    fun `a balanced group has no weak point`() {
        assertNull(detect(mapOf(CHEST to 0.5, QUADS to 0.5), mapOf(CHEST to 0.7, QUADS to 0.7)))
    }

    @Test
    fun `without enough data there is no weak point`() {
        assertNull(detect())
        assertNull(detect(emptyMap(), emptyMap()))
        assertNull(detect(mapOf(CHEST to 0.5)))
        assertNull(detect(mapOf(CHEST to 0.0, QUADS to 0.0)))
    }

    @Test
    fun `the bigger the gap, the more weekly sets, always within the healthy range`() {
        val small = detect(mapOf(CHEST to 0.60, QUADS to 0.55))!!
        val large = detect(mapOf(CHEST to 0.60, QUADS to 0.30))!!
        val huge = detect(mapOf(CHEST to 0.90, QUADS to 0.01))!!

        assertTrue(small.weeklySets < large.weeklySets)
        assertEquals(20, huge.weeklySets)
        assertTrue(small.weeklySets >= 10)
    }

    @Test
    fun `the result does not depend on the order of the members`() {
        val a = mapOf(CHEST to 0.8, QUADS to 0.6, BICEPS to 0.6)
        val b = mapOf(CHEST to 0.5, QUADS to 0.4, BICEPS to 0.4)

        assertEquals(detect(a, b), detect(b, a))
    }
}
