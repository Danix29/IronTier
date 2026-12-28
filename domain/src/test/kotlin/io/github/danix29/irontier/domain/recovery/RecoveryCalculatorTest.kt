package io.github.danix29.irontier.domain.recovery

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.hoursAgo
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class RecoveryCalculatorTest {
    private val calculator = RecoveryCalculator()

    private fun chest(sets: List<PerformedSet>) =
        calculator.evaluate(sets, EXERCISES, NOW).getValue(MuscleGroup.CHEST)

    private fun session(hours: Number, count: Int = 6, rir: Int = 0, id: Long = 1) =
        List(count) { set(BENCH, weightKg = 100.0, reps = 5, rir = rir, at = hoursAgo(hours), sessionId = id) }

    @Test
    fun `untrained muscles are recovered`() {
        val recovery = calculator.evaluate(emptyList(), EXERCISES, NOW)

        assertEquals(MuscleGroup.entries.toSet(), recovery.keys)
        recovery.values.forEach {
            assertEquals(MuscleRecovery(0.0, RecoveryStatus.RECOVERED, null, 0.0), it)
        }
    }

    @ParameterizedTest
    @CsvSource(
        "0, 1.0, FATIGUED",
        "18, 0.75, FATIGUED",
        "36, 0.5, FATIGUED",
        "37, 0.486, RECOVERING",
        "54, 0.25, RECOVERING",
        "71.9, 0.001, RECOVERING",
        "72, 0.0, RECOVERED",
        "200, 0.0, RECOVERED",
    )
    fun `a maximal session clears over 72 hours`(hours: Double, fatigue: Double, status: RecoveryStatus) {
        val chest = chest(session(hours))

        assertEquals(fatigue, chest.fatigue, 0.002)
        assertEquals(status, chest.status)
    }

    @Test
    fun `hours until recovered count down from 72`() {
        assertEquals(72.0, chest(session(0)).hoursUntilRecovered, 1e-6)
        assertEquals(12.0, chest(session(60)).hoursUntilRecovered, 1e-6)
        assertEquals(0.0, chest(session(80)).hoursUntilRecovered)
    }

    @ParameterizedTest
    @ValueSource(ints = [1, 2, 3, 6, 12, 30])
    fun `the recovery window always stays between 48 and 72 hours`(count: Int) {
        assertTrue(chest(session(0, count = count)).hoursUntilRecovered in 48.0..72.0)
    }

    @Test
    fun `half the dose needs a 60 hour window`() {
        assertEquals(60.0, chest(session(0, count = 3)).hoursUntilRecovered, 1e-6)
        assertEquals(0.5, chest(session(0, count = 3)).fatigue, 1e-9)
    }

    @Test
    fun `training to failure fatigues more than leaving repetitions in reserve`() {
        val failure = chest(session(24, count = 4, rir = 0))
        val reserve = chest(session(24, count = 4, rir = 3))

        assertTrue(failure.fatigue > reserve.fatigue)
        assertTrue(failure.hoursUntilRecovered > reserve.hoursUntilRecovered)
    }

    @Test
    fun `secondary muscles receive half the dose`() {
        val recovery = calculator.evaluate(session(0), EXERCISES, NOW)

        assertEquals(0.5, recovery.getValue(MuscleGroup.TRICEPS).fatigue, 1e-9)
        assertEquals(0.0, recovery.getValue(MuscleGroup.QUADS).fatigue)
    }

    @Test
    fun `fatigue from overlapping sessions adds up without exceeding one`() {
        val yesterday = session(24, id = 1)
        val today = session(1, id = 2)

        assertTrue(chest(session(48, count = 3, id = 1) + session(24, count = 3, id = 2)).fatigue > chest(session(24, count = 3)).fatigue)
        assertEquals(1.0, chest(yesterday + today).fatigue)
    }

    @Test
    fun `the last session of the muscle is reported`() {
        assertEquals(hoursAgo(10), chest(session(100, id = 1) + session(10, id = 2)).lastStimulusAt)
    }

    @Test
    fun `an old session still reports when it happened`() {
        val chest = chest(session(500))

        assertEquals(hoursAgo(500), chest.lastStimulusAt)
        assertEquals(RecoveryStatus.RECOVERED, chest.status)
    }

    @Test
    fun `a set dated in the future counts as just performed`() {
        assertEquals(1.0, chest(session(-5)).fatigue)
        assertEquals(72.0, chest(session(-5)).hoursUntilRecovered, 1e-6)
    }

    @Test
    fun `sets of deleted exercises are ignored`() {
        assertNull(chest(listOf(set(BENCH.copy(id = "deleted"), weightKg = 50.0, reps = 5))).lastStimulusAt)
    }
}
