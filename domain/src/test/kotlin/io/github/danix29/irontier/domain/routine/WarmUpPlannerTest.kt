package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WarmUpPlannerTest {
    private fun plan(exercises: List<PlannedExercise>, drills: List<MobilityDrill> = MobilityCatalog.drills) =
        WarmUpPlanner().plan(exercises, drills)

    private val squat = BENCH.copy(id = "squat", stimulus = mapOf(MuscleGroup.QUADS to 1.0))

    private fun planned(exercise: Exercise, weight: Double?) = PlannedExercise(
        exercise = exercise,
        sets = 3,
        target = SetTarget(6..10, 2),
        restSeconds = 120,
        suggestion = ProgressionSuggestion(weight, 6, ProgressionDecision.HOLD),
    )

    @Test
    fun `drills target the muscles of the day`() {
        val drills = plan(listOf(planned(BENCH, 80.0), planned(squat, 100.0))).drills

        assertTrue(drills.size in 1..5)
        assertTrue(drills.all { drill -> drill.muscles.any { it in setOf(MuscleGroup.CHEST, MuscleGroup.QUADS) } })
        assertTrue(drills.flatMap { it.muscles }.containsAll(listOf(MuscleGroup.CHEST, MuscleGroup.QUADS)))
    }

    @Test
    fun `the first compound ramps up to the working weight`() {
        val ramp = plan(listOf(planned(BENCH, 100.0))).rampSets

        assertEquals(
            listOf(RampSet("bench", 50, 8, 50.0), RampSet("bench", 70, 5, 70.0), RampSet("bench", 85, 2, 85.0)),
            ramp,
        )
    }

    @Test
    fun `the second compound needs a single ramp set and later ones none`() {
        val third = squat.copy(id = "third")
        val ramp = plan(listOf(planned(BENCH, 100.0), planned(squat, 100.0), planned(third, 100.0))).rampSets

        assertEquals(listOf(RampSet("squat", 70, 5, 70.0)), ramp.filter { it.exerciseId != "bench" })
    }

    @Test
    fun `an unknown working weight still gives percentages`() {
        val ramp = plan(listOf(planned(BENCH, null))).rampSets

        assertEquals(listOf(50, 70, 85), ramp.map { it.percent })
        assertTrue(ramp.all { it.weightKg == null })
    }

    @Test
    fun `barbell ramps never go below the empty bar nor repeat a weight`() {
        assertEquals(listOf(20.0, 25.0), plan(listOf(planned(BENCH, 30.0))).rampSets.map { it.weightKg })
        assertEquals(emptyList<RampSet>(), plan(listOf(planned(BENCH, 20.0))).rampSets)
    }

    @Test
    fun `isolation and body weight work needs no ramp`() {
        assertEquals(emptyList<RampSet>(), plan(listOf(planned(CUSTOM_CURL, 20.0), planned(PULL_UP, 0.0))).rampSets)
    }

    @Test
    fun `missing drills do not break the warm-up`() {
        assertEquals(emptyList<MobilityDrill>(), plan(listOf(planned(BENCH, 100.0)), drills = emptyList()).drills)
    }

    @Test
    fun `an empty day has an empty warm-up`() {
        assertEquals(WarmUp(emptyList(), emptyList()), plan(emptyList()))
    }
}
