package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.PLANK
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PersonalRecordTest {
    private val previous = listOf(set(BENCH, weightKg = 100.0, reps = 5, at = daysAgo(3)))

    @Test
    fun `beating the estimated maximum is a record`() {
        assertTrue(isPersonalRecord(set(BENCH, weightKg = 100.0, reps = 6), previous, BENCH))
        assertTrue(isPersonalRecord(set(BENCH, weightKg = 90.0, reps = 10), previous, BENCH))
    }

    @Test
    fun `matching it is not`() {
        assertFalse(isPersonalRecord(set(BENCH, weightKg = 100.0, reps = 5), previous, BENCH))
        assertFalse(isPersonalRecord(set(BENCH, weightKg = 95.0, reps = 5), previous, BENCH))
    }

    @Test
    fun `the first time with an exercise is not a record`() {
        assertFalse(isPersonalRecord(set(BENCH, weightKg = 100.0, reps = 5), emptyList(), BENCH))
        assertFalse(isPersonalRecord(set(BENCH, weightKg = 100.0, reps = 5), listOf(set(PULL_UP, reps = 5)), BENCH))
    }

    @Test
    fun `body weight counts where it is lifted`() {
        val before = listOf(set(PULL_UP, reps = 8, bodyWeightKg = 80.0, at = daysAgo(3)))

        assertTrue(isPersonalRecord(set(PULL_UP, reps = 8, bodyWeightKg = 82.0), before, PULL_UP))
        assertFalse(isPersonalRecord(set(PULL_UP, reps = 8, bodyWeightKg = 78.0), before, PULL_UP))
    }

    @Test
    fun `holds have no estimated maximum`() {
        assertFalse(isPersonalRecord(set(PLANK, seconds = 90), listOf(set(PLANK, seconds = 60, at = daysAgo(1))), PLANK))
    }
}
