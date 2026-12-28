package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.model.MuscleGroup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WarmUpDesignerTest {
    private fun ramps(vararg loads: Pair<String, Double?>) =
        WarmUpDesigner.design(loads.map { (id, kg) -> item(id, loadKg = kg) }, context()).ramps

    @Test
    fun `R061 every session starts with three easy minutes`() {
        assertEquals(3, WarmUpDesigner.design(items("bench_press"), context()).cardioMinutes)
    }

    @Test
    fun `R062 mobility is only for the muscles of the day`() {
        val drills = WarmUpDesigner.design(items("back_squat", "leg_curl"), context()).drills
        val muscles = setOf(MuscleGroup.QUADS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS)
        assertTrue(drills.isNotEmpty())
        assertTrue(drills.all { drill -> drill.muscles.any { it in muscles } })
    }

    @Test
    fun `R063 the heavier the work, the more approach sets`() {
        val counts = listOf(35.0, 55.0, 80.0, 120.0).map { ramps("bench_press" to it).size }
        assertEquals(listOf(1, 2, 3, 4), counts)
    }

    @Test
    fun `R064 approach sets lose repetitions as they gain weight and stay under the work`() {
        val ramp = ramps("bench_press" to 120.0)
        assertEquals(ramp.map { it.reps }.sortedDescending(), ramp.map { it.reps })
        assertEquals(ramp.map { it.weightKg!! }.sorted(), ramp.map { it.weightKg!! })
        assertTrue(ramp.all { it.weightKg!! < 120.0 && it.reps <= 8 })
    }

    @Test
    fun `R065 the second exercise of a pattern needs no approach`() {
        val ids = ramps("bench_press" to 80.0, "dumbbell_bench_press" to 60.0, "barbell_row" to 70.0).map { it.exerciseId }.toSet()
        assertEquals(setOf("bench_press", "barbell_row"), ids)
    }

    @Test
    fun `R066 the shoulder blades wake up before hanging and the glutes before squatting`() {
        fun drills(id: String) = WarmUpDesigner.design(items(id), context()).drills.map { it.id }
        assertTrue("scapular_pull_up" in drills("pull_up"))
        assertTrue("bird_dog" in drills("back_squat"))
        assertFalse("scapular_pull_up" in drills("back_squat"))
    }

    @Test
    fun `R067 early in the morning it takes two minutes more`() {
        assertEquals(5, WarmUpDesigner.design(items("bench_press"), context(hour = 8)).cardioMinutes)
        assertEquals(3, WarmUpDesigner.design(items("bench_press"), context(hour = 9)).cardioMinutes)
    }

    @Test
    fun `R068 from forty it takes two minutes more`() {
        assertEquals(5, WarmUpDesigner.design(items("bench_press"), context(age = 40)).cardioMinutes)
        assertEquals(7, WarmUpDesigner.design(items("bench_press"), context(age = 40, hour = 7)).cardioMinutes)
    }

    @Test
    fun `R069 the rest between approach sets counts`() {
        val light = WarmUpDesigner.design(listOf(item("bench_press", loadKg = 35.0)), context())
        val heavy = WarmUpDesigner.design(listOf(item("bench_press", loadKg = 120.0)), context())
        assertTrue(heavy.seconds - light.seconds >= 3 * WarmUpDesigner.RAMP_REST_SECONDS)
    }

    @Test
    fun `R070 static stretches are at the end and for what was trained`() {
        val warmUp = WarmUpDesigner.design(items("bench_press"), context())
        assertTrue(warmUp.coolDown.any { "Pectoral" in it })
        assertFalse(warmUp.coolDown.any { "Gemelo" in it })
        assertTrue(warmUp.drills.none { "stretch" in it.id })
    }

    @Test
    fun `an unknown working weight still gets percentages`() {
        val ramp = ramps("bench_press" to null)
        assertEquals(2, ramp.size)
        assertTrue(ramp.all { it.weightKg == null })
    }

    @Test
    fun `R070 every muscle has its stretch`() {
        for (exercise in CATALOG.values) assertTrue(WarmUpDesigner.design(items(exercise.id), context()).coolDown.isNotEmpty(), exercise.id)
    }
}
