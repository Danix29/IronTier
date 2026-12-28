package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.PLANK
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.routine.ProgressionDecision.ADD_REPS
import io.github.danix29.irontier.domain.routine.ProgressionDecision.CALIBRATE
import io.github.danix29.irontier.domain.routine.ProgressionDecision.DELOAD
import io.github.danix29.irontier.domain.routine.ProgressionDecision.HOLD
import io.github.danix29.irontier.domain.routine.ProgressionDecision.INCREASE_LOAD
import io.github.danix29.irontier.domain.routine.ProgressionDecision.RESUME
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ProgressionEngineTest {
    private val engine = ProgressionEngine()
    private val target = SetTarget(6..10, rir = 2)
    private val squat = BENCH.copy(id = "squat", stimulus = mapOf(MuscleGroup.QUADS to 1.0))

    private fun suggest(history: List<PerformedSet>, exercise: Exercise = BENCH, target: SetTarget = this.target) =
        engine.suggest(exercise, target, history, NOW)

    private fun session(
        weight: Double,
        reps: List<Int>,
        rir: Int = 2,
        days: Int = 3,
        exercise: Exercise = BENCH,
    ) = reps.map { set(exercise, weightKg = weight, reps = it, rir = rir, at = daysAgo(days)) }

    @Test
    fun `without history the user has to find a starting weight`() {
        assertEquals(ProgressionSuggestion(null, 6, CALIBRATE), suggest(emptyList()))
    }

    @Test
    fun `unloaded exercises start at zero kilos`() {
        assertEquals(ProgressionSuggestion(0.0, 6, CALIBRATE), suggest(emptyList(), PULL_UP))
        assertEquals(ProgressionSuggestion(0.0, 30, CALIBRATE), suggest(emptyList(), PLANK, SetTarget(30..60, 2)))
    }

    @Test
    fun `reaching the top of the range with reserve adds load`() {
        assertEquals(ProgressionSuggestion(82.5, 6, INCREASE_LOAD), suggest(session(80.0, listOf(10, 10, 10))))
    }

    @Test
    fun `lower body compounds progress in larger steps`() {
        val history = session(100.0, listOf(10, 10), exercise = squat)

        assertEquals(105.0, suggest(history, squat).weightKg)
    }

    @Test
    fun `light loads progress in one kilo steps`() {
        val history = session(12.0, listOf(10, 10), exercise = CUSTOM_CURL)

        assertEquals(13.0, suggest(history, CUSTOM_CURL).weightKg)
    }

    @Test
    fun `reaching the top of the range too close to failure holds the load`() {
        assertEquals(ProgressionSuggestion(80.0, 10, HOLD), suggest(session(80.0, listOf(10, 10, 10), rir = 0)))
    }

    @Test
    fun `inside the range the weakest set gains one repetition`() {
        assertEquals(ProgressionSuggestion(80.0, 8, ADD_REPS), suggest(session(80.0, listOf(9, 8, 7))))
    }

    @Test
    fun `one failed session holds the load`() {
        assertEquals(ProgressionSuggestion(80.0, 6, HOLD), suggest(session(80.0, listOf(6, 5, 4))))
    }

    @Test
    fun `two failed sessions in a row trigger a deload`() {
        val history = session(80.0, listOf(5, 4), days = 6) + session(80.0, listOf(5, 5), days = 3)

        assertEquals(ProgressionSuggestion(70.0, 6, DELOAD), suggest(history))
    }

    @Test
    fun `a good session in between clears the failure count`() {
        val history = session(80.0, listOf(5), days = 9) + session(80.0, listOf(8), days = 6) + session(80.0, listOf(5), days = 3)

        assertEquals(HOLD, suggest(history).decision)
    }

    @Test
    fun `after a deload the lighter load is not cut again`() {
        val history = session(80.0, listOf(5), days = 9) + session(80.0, listOf(5), days = 6) + session(70.0, listOf(5), days = 3)

        assertEquals(ProgressionSuggestion(70.0, 6, HOLD), suggest(history))
    }

    @Test
    fun `a break longer than three weeks resumes ten percent lighter`() {
        assertEquals(INCREASE_LOAD, suggest(session(80.0, listOf(10), days = 21)).decision)
        assertEquals(ProgressionSuggestion(70.0, 6, RESUME), suggest(session(80.0, listOf(10), days = 22)))
    }

    @Test
    fun `lighter back-off sets do not hide the working sets`() {
        val history = session(80.0, listOf(10, 10)) + session(60.0, listOf(4))

        assertEquals(82.5, suggest(history).weightKg)
    }

    @Test
    fun `a loaded exercise never drops to zero kilos`() {
        val history = session(1.0, listOf(3), days = 6, exercise = CUSTOM_CURL) +
            session(1.0, listOf(3), days = 3, exercise = CUSTOM_CURL)

        assertEquals(1.0, suggest(history, CUSTOM_CURL).weightKg)
    }

    @Test
    fun `mastered body weight exercises start adding load`() {
        assertEquals(1.0, suggest(session(0.0, listOf(10, 10), exercise = PULL_UP), PULL_UP).weightKg)
    }

    @Test
    fun `timed exercises progress in seconds, even past the range`() {
        val timed = SetTarget(30..60, 2)

        assertEquals(
            ProgressionSuggestion(0.0, 45, ADD_REPS),
            suggest(listOf(set(PLANK, seconds = 40, rir = 2, at = daysAgo(2))), PLANK, timed),
        )
        assertEquals(
            ProgressionSuggestion(0.0, 65, ADD_REPS),
            suggest(listOf(set(PLANK, seconds = 60, rir = 2, at = daysAgo(2))), PLANK, timed),
        )
    }

    @Test
    fun `history of other exercises is ignored`() {
        assertEquals(CALIBRATE, suggest(session(100.0, listOf(5), exercise = squat)).decision)
    }

    @Test
    fun `targets must be possible`() {
        assertThrows<IllegalArgumentException> { SetTarget(IntRange.EMPTY, 2) }
        assertThrows<IllegalArgumentException> { SetTarget(0..5, 2) }
        assertThrows<IllegalArgumentException> { SetTarget(6..10, 11) }
    }
}
