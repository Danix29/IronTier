package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.MovementPattern
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.DayFocus
import io.github.danix29.irontier.domain.routine.PlannedExercise
import io.github.danix29.irontier.domain.routine.ProgressionDecision
import io.github.danix29.irontier.domain.routine.ProgressionSuggestion
import io.github.danix29.irontier.domain.routine.RoutineDay
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.routine.WarmUp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BalanceEngineTest {
    private fun day(vararg sets: Pair<String, Int>) = RoutineDay(
        DayFocus.FULL_BODY,
        sets.map { (id, count) ->
            val exercise = CATALOG.getValue(id)
            val suggestion = ProgressionSuggestion(null, 8, ProgressionDecision.CALIBRATE)
            PlannedExercise(exercise, count, SetPrescription.targetFor(exercise, profile()), 90, suggestion)
        },
        WarmUp(emptyList(), emptyList()),
    )
    private fun rebalance(vararg days: RoutineDay) = BalanceEngine.rebalance(days.toList(), CATALOG.values.toList(), profile())
    private fun List<RoutineDay>.setsOf(filter: (MovementPattern) -> Boolean) =
        flatMap { it.exercises }.filter { filter(ExerciseTraits.of(it.exercise).pattern) }.sumOf { it.sets }
    private fun order(vararg ids: String, context: CoachContext = context()) = BalanceEngine.order(items(*ids), context).ids()

    @Test
    fun `R021 pulling catches up with pushing`() {
        val week = rebalance(day("bench_press" to 4, "overhead_press" to 3, "lat_pulldown" to 3, "machine_row" to 2))
        assertEquals(7, week.setsOf { it.isPush })
        assertEquals(7, week.setsOf { it.isPull })
    }

    @Test
    fun `a full day trades sets instead of getting longer`() {
        val week = BalanceEngine.rebalance(listOf(day("bench_press" to 5, "lat_pulldown" to 3), day("bench_press" to 5), day("cable_fly" to 5)), CATALOG.values.toList(), profile(), SetLimits(day = 8))
        assertEquals(listOf(3, 5), week.first().exercises.map { it.sets })
    }

    @Test
    fun `R022 quadriceps never exceed one and a half times the hamstrings`() {
        val week = rebalance(day("back_squat" to 4, "leg_extension" to 3, "leg_curl" to 2))
        val quads = week.setsOf { it == MovementPattern.SQUAT || it == MovementPattern.KNEE_EXTENSION }
        val hamstrings = week.setsOf { it == MovementPattern.KNEE_FLEXION || it == MovementPattern.HINGE }
        assertTrue(quads <= hamstrings * 1.5, "$quads / $hamstrings")
    }

    @Test
    fun `R023 a week with two horizontal pulls swaps one for a vertical pull`() {
        val week = rebalance(day("machine_row" to 3), day("seated_cable_row" to 3))
        assertEquals(3, week.setsOf { it == MovementPattern.HORIZONTAL_PULL })
        assertEquals(3, week.setsOf { it == MovementPattern.VERTICAL_PULL })
    }

    @Test
    fun `R024 the most demanding exercises go first`() {
        assertEquals(listOf("deadlift", "leg_press", "leg_curl"), order("leg_curl", "leg_press", "deadlift"))
    }

    @Test
    fun `R025 two exercises for the same muscle are kept apart`() {
        val order = order("machine_chest_press", "dumbbell_bench_press", "lat_pulldown", "machine_row")
        val muscles = order.map { CATALOG.getValue(it).primaryMuscles }
        assertTrue(muscles.zipWithNext().all { (a, b) -> a != b }, order.toString())
    }

    @Test
    fun `R026 for one muscle the stretched exercise goes first`() {
        assertEquals("overhead_triceps_extension", order("triceps_pushdown", "overhead_triceps_extension").first())
    }

    @Test
    fun `R027 one-sided work says so and takes twice the time`() {
        val row = BalanceEngine.describe(item("dumbbell_row"))
        assertTrue(row.notes.any { it.rule == "R027" })
        val single = item("dumbbell_row").copy(tempo = Tempo(2, 0, 1, 0))
        val double = item("machine_row").copy(tempo = Tempo(2, 0, 1, 0))
        assertEquals(2.0, GymLogistics.workSeconds(single, context()).toDouble() / GymLogistics.workSeconds(double, context()), 0.01)
    }

    @Test
    fun `R028 two exercises that load the spine are not consecutive`() {
        val order = order("deadlift", "barbell_row", "leg_press")
        assertEquals(listOf("deadlift", "leg_press", "barbell_row"), order)
    }

    @Test
    fun `R029 direct grip work waits for every pull`() {
        assertEquals("wrist_curl", order("wrist_curl", "lat_pulldown", "deadlift").last())
    }

    @Test
    fun `R030 direct trunk work waits for the axial lifts`() {
        assertEquals("hanging_leg_raise", order("hanging_leg_raise", "back_squat", "romanian_deadlift").last())
    }
}
