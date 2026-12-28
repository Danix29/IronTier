package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.session.SetDraft
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutoregulatorTest {
    private val bench = CATALOG.getValue("bench_press")
    private fun declining(id: String) =
        session(id, 9, 60.0, 10) + session(id, 6, 60.0, 8) + session(id, 2, 60.0, 5)
    private fun next(rir: Int, reps: List<Int> = listOf(8)) = Autoregulator.nextSet(
        draft = SetDraft(60.0, 8, 2),
        exercise = bench,
        done = reps.flatMap { session("bench_press", 0, 60.0, it, sets = 1, rir = rir) },
        targetRir = 2,
        loads = GymLoads(),
    )

    @Test
    fun `R011 a bad day takes five percent off and leaves one more in reserve`() {
        val item = Autoregulator.applyReadiness(item("bench_press"), Readiness.LOW)
        assertEquals(0.95, item.loadFactor, 1e-9)
        assertEquals(3, item.target.rir)
    }

    @Test
    fun `R012 a great day only pushes the isolation work`() {
        assertEquals(0, Autoregulator.applyReadiness(item("cable_fly"), Readiness.HIGH).target.rir)
        assertEquals(2, Autoregulator.applyReadiness(item("bench_press"), Readiness.HIGH).target.rir)
    }

    @Test
    fun `R013 a five percent drop in strength removes one set`() {
        val context = context(history = declining("bench_press"))
        assertEquals(3, Autoregulator.applyTrend(item("bench_press", sets = 4), context).sets)
        val stable = context(history = session("bench_press", 6, 60.0, 8) + session("bench_press", 2, 60.0, 8))
        assertEquals(4, Autoregulator.applyTrend(item("bench_press", sets = 4), stable).sets)
    }

    @Test
    fun `R014 three exercises declining at once bring the deload forward`() {
        val two = declining("bench_press") + declining("barbell_row")
        assertFalse(Autoregulator.needsDeload(context(history = two)))
        val three = context(history = two + declining("back_squat"))
        assertTrue(Autoregulator.needsDeload(three))
        assertTrue(Periodizer.phase(three).isDeload)
    }

    @Test
    fun `R015 a fatigued muscle loses a set and an exhausted one keeps two`() {
        fun sets(fatigue: Double) = Autoregulator
            .applyFatigue(item("bench_press", sets = 4), context(recovery = fatigued(MuscleGroup.CHEST, fatigue))).sets
        assertEquals(listOf(4, 3, 2), listOf(0.3, 0.6, 0.9).map(::sets))
    }

    @Test
    fun `R016 a set two repetitions harder than planned lowers the next one`() {
        assertEquals(55.0, next(rir = 0).draft.weightKg)
    }

    @Test
    fun `R017 a set two repetitions easier than planned raises the next one`() {
        assertEquals(62.5, next(rir = 4).draft.weightKg)
        assertEquals(60.0, next(rir = 3).draft.weightKg)
    }

    @Test
    fun `R018 losing a quarter of the repetitions adds thirty seconds of rest`() {
        assertEquals(30, next(rir = 2, reps = listOf(10, 7)).extraRestSeconds)
        assertEquals(0, next(rir = 2, reps = listOf(10, 9)).extraRestSeconds)
    }

    @Test
    fun `R019 no muscle goes over twenty sets in a week counting what is already done`() {
        val done = session("bench_press", 2, 60.0, sets = 10) + session("cable_fly", 3, 20.0, sets = 7)
        val items = Autoregulator.capWeeklyVolume(listOf(item("bench_press", 3), item("cable_fly", 3)), context(history = done))
        assertEquals(listOf(3), items.map { it.sets })
        assertEquals(2, Autoregulator.capWeeklyVolume(items("bench_press", "cable_fly"), context()).size)
    }

    @Test
    fun `R020 three sessions to failure in a compound give one back to the reserve`() {
        val failing = (1..3).flatMap { session("bench_press", it * 3, 60.0, 8, rir = 0) }
        assertEquals(3, Autoregulator.applyFailureHabit(item("bench_press"), context(history = failing)).target.rir)
        assertEquals(2, Autoregulator.applyFailureHabit(item("bench_press"), context(history = failing.drop(3))).target.rir)
    }

    @Test
    fun `R013 and R014 more repetitions with less weight are not a drop`() {
        val light = session("lat_pulldown", 6, 60.0, 12, rir = 0) + session("lat_pulldown", 2, 50.0, 20, rir = 0)
        assertEquals(3, Autoregulator.applyTrend(item("lat_pulldown", 3), context(history = light)).sets)
    }

    @Test
    fun `R019 half of the work of helping muscles counts, and one lonely set is not worth it`() {
        val pulls = (1..5).flatMap { session("lat_pulldown", it, 50.0, sets = 4) } // 20 for the lats, 10 for the biceps
        val curls = (1..3).flatMap { session("dumbbell_curl", it, 20.0, sets = 3) } // 19 for the biceps
        val day = Autoregulator.capWeeklyVolume(listOf(item("bench_press", 3), item("barbell_curl", 3)), context(history = pulls + curls))
        assertEquals(listOf("bench_press"), day.ids())
        val full = (1..5).flatMap { session("bench_press", it, 50.0, sets = 4) }
        val only = Autoregulator.capWeeklyVolume(items("dumbbell_bench_press", "machine_chest_press"), context(history = full))
        assertEquals(listOf(2), only.map { it.sets }, "there is always something to do")
    }
}
