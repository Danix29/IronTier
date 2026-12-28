package io.github.danix29.irontier.domain.nutrition

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class HydrationPlannerTest {
    private fun goal(weight: Double = 80.0, age: Int = 25, training: TrainingLoad = TrainingLoad.NONE, adjustment: Int = 0) =
        HydrationPlanner.goal(weight, age, training, adjustment)

    @Test
    fun `a rest day depends on weight and age`() {
        assertEquals(2800, goal().totalMl)
        assertEquals(2400, goal(age = 60).totalMl)
        assertTrue(goal(weight = 60.0).totalMl < goal().totalMl)
    }

    @Test
    fun `training adds water with its length and intensity`() {
        assertEquals(600, goal(training = TrainingLoad(60, 1.0)).trainingMl)
        assertEquals(300, goal(training = TrainingLoad(60, 0.0)).trainingMl)
        assertEquals(goal().totalMl + 600, goal(training = TrainingLoad(60, 1.0)).totalMl)
    }

    @Test
    fun `the user can move the goal but not out of safe limits`() {
        assertEquals(3300, goal(adjustment = 500).totalMl)
        assertEquals(HydrationPlanner.RANGE_ML.first, goal(weight = 40.0, adjustment = -2000).totalMl)
        assertEquals(HydrationPlanner.RANGE_ML.last, goal(weight = 200.0, adjustment = 2000).totalMl)
        assertTrue((40..150).all { goal(weight = it.toDouble()).totalMl % 50 == 0 })
    }

    @Test
    fun `a session left open does not ask for litres`() {
        val forgotten = listOf(0L, 12 * 3600L).map { set(BENCH, 80.0, 8, rir = 0, at = NOW.plusSeconds(it), sessionId = 1) }
        assertEquals(180, TrainingLoad.of(forgotten).minutes)
    }

    @Test
    fun `impossible values are refused`() {
        for (weight in listOf(0.0, -80.0, Double.NaN, Double.POSITIVE_INFINITY)) assertThrows<IllegalArgumentException> { goal(weight = weight) }
        assertThrows<IllegalArgumentException> { TrainingLoad(-1, 0.5) }
        for (intensity in listOf(-0.1, 1.1, Double.NaN)) assertThrows<IllegalArgumentException> { TrainingLoad(60, intensity) }
        assertEquals(HydrationPlanner.RANGE_ML.last, goal(training = TrainingLoad(Int.MAX_VALUE, 1.0), adjustment = Int.MAX_VALUE).totalMl)
    }

    @Test
    fun `the load of a session comes from its sets`() {
        val hard = List(4) { set(BENCH, 80.0, 8, rir = 0, at = NOW.plusSeconds(it * 900L), sessionId = 1) }
        assertEquals(TrainingLoad(48, 1.0), TrainingLoad.of(hard))
        assertEquals(0.5, TrainingLoad.of(hard.map { it.copy(rir = 2) }).intensity, 1e-9)
        assertEquals(TrainingLoad.NONE, TrainingLoad.of(emptyList()))
        // Two sessions the same day do not count the hours in between.
        val evening = hard.map { it.copy(sessionId = 99, completedAt = it.completedAt.plusSeconds(6 * 3600)) }
        assertEquals(96, TrainingLoad.of(hard + evening).minutes)
    }
}
