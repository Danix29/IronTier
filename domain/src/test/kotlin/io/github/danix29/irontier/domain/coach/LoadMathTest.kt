package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.ProgressionDecision
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.SetTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class LoadMathTest {
    private val loads = GymLoads()
    private fun round(id: String, kg: Double) = LoadMath.roundDown(kg, CATALOG.getValue(id), loads)
    private fun assign(id: String, context: CoachContext, target: SetTarget = SetTarget(6..10, 2)) =
        LoadMath.assign(item(id, target = target), context)

    @Test
    fun `R051 every weight can be loaded with the real equipment`() {
        assertEquals(62.5, round("bench_press", 64.9))
        assertEquals(44.0, round("dumbbell_bench_press", 47.0)) // two dumbbells of 22
        assertEquals(22.0, round("goblet_squat", 23.9)) // one dumbbell
        assertEquals(55.0, round("lat_pulldown", 59.0))
        val fine = GymLoads(platesKg = listOf(20.0, 10.0, 5.0, 2.5))
        assertEquals(60.0, LoadMath.roundDown(64.9, CATALOG.getValue("bench_press"), fine))
    }

    @Test
    fun `R052 the plates of each side add up to the bar`() {
        val bench = CATALOG.getValue("bench_press")
        assertEquals(listOf(25.0, 5.0, 1.25), LoadMath.platesPerSide(82.5, bench, loads))
        assertEquals(emptyList<Double>(), LoadMath.platesPerSide(20.0, bench, loads))
        assertNull(LoadMath.platesPerSide(40.0, CATALOG.getValue("lat_pulldown"), loads))
    }

    @Test
    fun `R052 the plates add up with any set of plates`() {
        val bench = CATALOG.getValue("bench_press")
        val few = GymLoads(platesKg = listOf(25.0, 15.0))
        assertEquals(listOf(15.0, 15.0), LoadMath.platesPerSide(80.0, bench, few))
        assertEquals(70.0, LoadMath.roundDown(79.0, bench, few))
        assertEquals(listOf(25.0), LoadMath.platesPerSide(70.0, bench, few))
        assertEquals(50.0, LoadMath.nextUp(20.0, bench, few))
        assertEquals(50.0, LoadMath.nextDown(70.0, bench, few))
        for (plates in listOf(few.platesKg, listOf(20.0, 7.5), listOf(1.25), listOf(10.0, 0.25), GymLoads().platesKg)) {
            val odd = GymLoads(barKg = 15.0, platesKg = plates)
            for (kg in 15..300) {
                val loadable = LoadMath.roundDown(kg + 0.4, bench, odd)
                assertEquals(loadable, 15 + 2 * LoadMath.platesPerSide(loadable, bench, odd)!!.sum(), 1e-9, "$plates $kg")
                assertEquals(loadable, LoadMath.roundDown(loadable, bench, odd), 1e-9)
                assertTrue(loadable <= kg + 0.4 && LoadMath.nextUp(loadable, bench, odd)!! > kg + 0.4, "$plates $kg")
            }
        }
    }

    @Test
    fun `no load goes over what can be saved, and nonsense is refused`() {
        for (id in listOf("bench_press", "leg_press", "lat_pulldown", "pull_up")) {
            val exercise = CATALOG.getValue(id)
            assertTrue(round(id, 5000.0) <= PerformedSet.MAX_WEIGHT_KG, id)
            assertNull(LoadMath.nextUp(PerformedSet.MAX_WEIGHT_KG, exercise, loads), id)
            assertThrows<IllegalArgumentException> { round(id, Double.NaN) }
        }
        val giant = assign("leg_press", context(history = session("leg_press", 3, 999.0, 10)))
        assertTrue(giant.toRoutineExercise().weightKg!! <= PerformedSet.MAX_WEIGHT_KG)
        assertThrows<IllegalArgumentException> { GymLoads(platesKg = listOf(20.0, 0.1)) }
    }

    @Test
    fun `R053 a barbell exercise never asks for less than the bar`() {
        assertEquals(20.0, round("overhead_press", 12.0))
    }

    @Test
    fun `R054 rounding never adds weight unless it is the lightest option`() {
        for (id in listOf("bench_press", "dumbbell_curl", "cable_fly", "leg_press")) {
            for (kg in 21..120) assertTrue(round(id, kg + 0.7) <= kg + 0.7, "$id $kg")
        }
    }

    @Test
    fun `R055 a jump over ten percent waits for three more repetitions`() {
        val light = assign("lateral_raise", context(history = session("lateral_raise", 3, 12.0, 15)), SetTarget(10..15, 2))
        assertEquals(12.0, light.loadKg)
        assertEquals(16, light.targetAmount)
        assertEquals(10..18, light.target.range)
        val ready = assign("lateral_raise", context(history = session("lateral_raise", 3, 12.0, 18)), SetTarget(10..15, 2))
        assertEquals(16.0, ready.loadKg)
    }

    @Test
    fun `R056 lower body compounds climb two steps and the rest one`() {
        fun next(id: String) = ProgressionEngine()
            .suggest(CATALOG.getValue(id), SetTarget(6..10, 2), session(id, 3, 100.0, 10), NOW).weightKg
        assertEquals(105.0, next("back_squat"))
        assertEquals(102.5, next("bench_press"))
    }

    @Test
    fun `R057 the working weight comes from the maximum, the repetitions and the reserve`() {
        assertEquals(100 / (1 + 10 / 30.0), LoadMath.workingWeightKg(100.0, reps = 8, rir = 2), 1e-9)
        assertEquals(100.0, LoadMath.workingWeightKg(100.0, reps = 1, rir = 0), 1e-9)
        // Coming from a light day, the heavy one is calculated instead of adding one step to the light weight.
        val heavy = assign("bench_press", context(history = session("bench_press", 3, 60.0, 13)), SetTarget(4..6, 2))
        assertEquals(65.0, heavy.loadKg)
    }

    @Test
    fun `R058 with a strength goal only the first set is the heavy one`() {
        val strength = context(profile(goal = TrainingGoal.STRENGTH), history = session("bench_press", 3, 100.0, 7))
        assertEquals(90.0, assign("bench_press", strength).backOffKg)
        assertNull(assign("bench_press", context(history = session("bench_press", 3, 100.0, 7))).backOffKg)
    }

    @Test
    fun `R059 the first weight comes from the marks with a margin`() {
        val marks = listOf(BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 1))
        val direct = assign("bench_press", context(marks = marks)).loadKg!!
        assertEquals(70.0, direct) // 100 / (1 + 8 / 30) x 0.9
        val related = assign("dumbbell_bench_press", context(marks = marks)).loadKg!!
        assertTrue(related in 40.0..56.0, "$related")
        assertNull(assign("leg_curl", context(marks = marks)).loadKg)
        assertEquals(ProgressionDecision.CALIBRATE, assign("bench_press", context(marks = marks)).decision)
    }

    @Test
    fun `R060 past the heaviest dumbbell the repetitions grow`() {
        assertEquals(80.0, round("dumbbell_bench_press", 95.0))
        val capped = assign("dumbbell_bench_press", context(history = session("dumbbell_bench_press", 3, 80.0, 10)))
        assertEquals(80.0, capped.loadKg)
        assertEquals(6..13, capped.target.range)
        assertEquals(11, capped.targetAmount)
    }

    @Test
    fun `a weight the user already lifted is never rounded away`() {
        assertEquals(47.0, assign("lat_pulldown", context(history = session("lat_pulldown", 3, 47.0, 7))).loadKg)
    }

    @Test
    fun `timed exercises only get their seconds`() {
        val plank = assign("plank", context(history = session("plank", 3, seconds = 45)), SetTarget(30..60, 2))
        assertNull(plank.loadKg)
        assertEquals(50, plank.targetAmount)
    }

    @Test
    fun `R056 the steps are those of the gym`() {
        val context = context(history = session("back_squat", 3, 100.0, 10) + session("dumbbell_lunge", 3, 60.0, 10))
        assertEquals(105.0, assign("back_squat", context).loadKg)
        assertEquals(64.0, assign("dumbbell_lunge", context).loadKg) // Two steps would be over ten percent.
    }

    @Test
    fun `R057 going there and back gives the same weight, also with many repetitions`() {
        val context = context(history = session("lat_pulldown", 3, 60.0, 25, rir = 2))
        val target = SetTarget(14..16, 2)
        assertEquals(60.0 * (1 + 16 / 30.0) / (1 + 16 / 30.0), LoadMath.workingWeightKg(60.0 * (1 + 16 / 30.0), 14, 2), 1e-9)
        // 25 repetitions with 60 kg are credited as the 16 that are asked for, not as 12.
        assertEquals(60.0, assign("lat_pulldown", context, target).loadKg)
    }

    @Test
    fun `R060 the note of the heaviest dumbbell says so`() {
        val top = assign("dumbbell_row", context(history = session("dumbbell_row", 3, 40.0, 10)))
        assertTrue(top.notes.any { it.rule == "R060" }, "${top.notes}")
        assertTrue(top.notes.none { it.rule == "R055" })
    }
}
