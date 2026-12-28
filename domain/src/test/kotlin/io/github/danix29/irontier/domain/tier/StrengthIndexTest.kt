package io.github.danix29.irontier.domain.tier

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.CALF_RAISE
import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.PLANK
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.model.BiologicalSex.FEMALE
import io.github.danix29.irontier.domain.model.BiologicalSex.MALE
import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StrengthIndexTest {
    @Test
    fun `the published 90th percentile scores one for each sex at reference body weight`() {
        val male = set(BENCH, weightKg = 80 * 1.95, reps = 1, bodyWeightKg = 80.0)
        val female = set(BENCH, weightKg = 65 * 1.35, reps = 1, bodyWeightKg = 65.0)

        assertEquals(1.0, StrengthIndex.of(male, BENCH, MALE)!!, 1e-9)
        assertEquals(1.0, StrengthIndex.of(female, BENCH, FEMALE)!!, 1e-9)
    }

    @Test
    fun `the same lift ranks higher for women`() {
        val lift = set(BENCH, weightKg = 60.0, reps = 5, bodyWeightKg = 65.0)

        assertTrue(StrengthIndex.of(lift, BENCH, FEMALE)!! > StrengthIndex.of(lift, BENCH, MALE)!!)
    }

    @Test
    fun `the same lift ranks higher for a lighter lifter`() {
        val light = set(BENCH, weightKg = 100.0, reps = 1, bodyWeightKg = 60.0)
        val heavy = set(BENCH, weightKg = 100.0, reps = 1, bodyWeightKg = 110.0)

        assertTrue(StrengthIndex.of(light, BENCH, MALE)!! > StrengthIndex.of(heavy, BENCH, MALE)!!)
    }

    @Test
    fun `allometric scaling does not demand proportional strength from heavy lifters`() {
        val reference = set(BENCH, weightKg = 80.0, reps = 1, bodyWeightKg = 80.0)
        val heavy = set(BENCH, weightKg = 120.0, reps = 1, bodyWeightKg = 120.0)

        assertTrue(StrengthIndex.of(heavy, BENCH, MALE)!! > StrengthIndex.of(reference, BENCH, MALE)!!)
    }

    @Test
    fun `body weight counts as load in a pull-up`() {
        val strict = set(PULL_UP, reps = 1, bodyWeightKg = 80.0)

        assertEquals(1.0 / (MainLift.BENCH_PRESS.masterRatio(MALE) * 0.9), StrengthIndex.of(strict, PULL_UP, MALE)!!, 1e-9)
    }

    @Test
    fun `added weight improves a pull-up`() {
        val strict = set(PULL_UP, reps = 5)
        val weighted = set(PULL_UP, weightKg = 20.0, reps = 5)

        assertTrue(StrengthIndex.of(weighted, PULL_UP, MALE)!! > StrengthIndex.of(strict, PULL_UP, MALE)!!)
    }

    @Test
    fun `calves are ranked by repetitions and sex`() {
        assertEquals(0.5, StrengthIndex.of(set(CALF_RAISE, reps = 24), CALF_RAISE, MALE)!!, 1e-9)
        assertEquals(0.5, StrengthIndex.of(set(CALF_RAISE, reps = 21), CALF_RAISE, FEMALE)!!, 1e-9)
    }

    @Test
    fun `core is ranked by hold time`() {
        assertEquals(0.4, StrengthIndex.of(set(PLANK, seconds = 120), PLANK, MALE)!!, 1e-9)
    }

    @Test
    fun `an exercise without a standard cannot be ranked`() {
        assertNull(StrengthIndex.of(set(CUSTOM_CURL, weightKg = 20.0, reps = 10), CUSTOM_CURL, MALE))
    }

    @Test
    fun `a set recorded in the wrong unit cannot be ranked`() {
        assertNull(StrengthIndex.of(set(BENCH, weightKg = 100.0, seconds = 30), BENCH, MALE))
        assertNull(StrengthIndex.of(set(PLANK, reps = 10), PLANK, MALE))
        assertNull(StrengthIndex.of(set(CALF_RAISE, seconds = 30), CALF_RAISE, MALE))
    }
}
