package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.SetTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PeriodizerTest {
    private val base = SetTarget(6..10, rir = 2)
    private fun phase(week: Int, length: Int = 5, isReturn: Boolean = false) = BlockPhase(week, length, block = 0, isReturn = isReturn, startedAt = NOW)
    private fun apply(phase: BlockPhase, context: CoachContext = context(), id: String = "bench_press", sets: Int = 3) =
        Periodizer.apply(listOf(item(id, sets, base)), phase, context).single()

    @Test
    fun `R001 the block lasts longer for beginners and always ends with a deload`() {
        val lengths = ExperienceLevel.entries.map { Periodizer.phase(context(profile(experience = it))).length }
        assertEquals(listOf(6, 5, 4), lengths)
        val lastWeek = Periodizer.phase(context(history = block("bench_press", weeks = 5)))
        assertEquals(5, lastWeek.week)
        assertTrue(lastWeek.isDeload)
        assertEquals(1, Periodizer.phase(context(history = block("bench_press", weeks = 6))).week)
    }

    @Test
    fun `R002 effort rises along the block`() {
        assertEquals(listOf(3, 2, 2, 1), (1..4).map { apply(phase(it)).target.rir })
    }

    @Test
    fun `R003 the deload keeps sixty percent of the sets`() {
        assertEquals(3, apply(phase(5), sets = 5).sets)
        assertEquals(2, apply(phase(5), sets = 3).sets)
    }

    @Test
    fun `R004 the deload also takes weight off and leaves more in reserve`() {
        val deload = apply(phase(5))
        assertEquals(0.9, deload.loadFactor, 1e-9)
        assertEquals(4, deload.target.rir)
    }

    @Test
    fun `R005 the second time a kind of day repeats it moves to higher repetitions`() {
        assertEquals(6..10, apply(phase(2)).target.range)
        assertEquals(9..13, apply(phase(2), context(occurrence = 1)).target.range)
    }

    @Test
    fun `R006 the first compound gains one set every two weeks of load`() {
        val items = listOf(item("bench_press", 3, base), item("barbell_row", 3, base))
        val sets = (1..5).map { week -> Periodizer.apply(items, phase(week, length = 6), context()).map { it.sets } }
        assertEquals(listOf(listOf(3, 3), listOf(3, 3), listOf(4, 3), listOf(4, 3), listOf(5, 3)), sets)
    }

    @Test
    fun `R007 beginners do not undulate`() {
        val beginner = context(profile(experience = ExperienceLevel.BEGINNER), occurrence = 1)
        assertEquals(6..10, apply(phase(2), beginner).target.range)
    }

    @Test
    fun `R008 after two weeks away the first one uses sixty percent of the sets`() {
        val phase = Periodizer.phase(context(history = session("bench_press", daysAgo = 20)))
        assertTrue(phase.isReturn)
        assertEquals(1, phase.week)
        assertEquals(3, apply(phase, sets = 4).sets)
        assertFalse(Periodizer.phase(context()).isReturn)
        assertFalse(Periodizer.phase(context(history = session("bench_press", daysAgo = 5))).isReturn)
    }

    @Test
    fun `R009 with a strength goal the last loading week lowers the repetitions of the compounds`() {
        val strength = context(profile(goal = TrainingGoal.STRENGTH))
        assertEquals(5..9, apply(phase(4), strength).target.range)
        assertEquals(6..10, apply(phase(3), strength).target.range)
        assertEquals(6..10, apply(phase(4), strength, id = "cable_fly").target.range)
    }

    @Test
    fun `R010 a pattern trained heavy in the last two days becomes moderate`() {
        val heavy = session("dumbbell_bench_press", daysAgo = 1.5, weightKg = 60.0, reps = 5)
        assertEquals(9..13, apply(phase(2), context(history = heavy)).target.range)
        val old = session("dumbbell_bench_press", daysAgo = 3, weightKg = 60.0, reps = 5)
        assertEquals(6..10, apply(phase(2), context(history = old)).target.range)
    }

    @Test
    fun `R001 a day saved with the clock ahead does not break the block`() {
        val phase = Periodizer.phase(context(history = session("bench_press", -10) + session("bench_press", 2)))
        assertEquals(1, phase.week)
        assertEquals(0, phase.block)
    }

    @Test
    fun `R005 and R010 leave timed exercises in seconds`() {
        val hold = SetTarget(30..60, 2)
        fun range(context: CoachContext) = Periodizer.apply(listOf(item("dead_hang", 3, hold)), phase(2), context).single().target.range
        assertEquals(30..60, range(context(occurrence = 1)))
        assertEquals(30..60, range(context(history = session("reverse_curl", 1, 30.0, 5))))
    }

    @Test
    fun `R009 the last heavy week also counts on the repeated day`() {
        val strength = profile(goal = TrainingGoal.STRENGTH, experience = ExperienceLevel.INTERMEDIATE)
        assertEquals(5..9, apply(phase(4), context(strength, occurrence = 1)).target.range)
    }

    @Test
    fun `R010 a hard bodyweight set is heavy too, and an easy one is not`() {
        fun range(rir: Int) = apply(phase(2), context(history = session("pull_up", 1, reps = 4, rir = rir)), id = "lat_pulldown").target.range
        assertEquals(9..13, range(rir = 1))
        assertEquals(6..10, range(rir = 8))
    }
}
