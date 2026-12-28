package io.github.danix29.irontier.domain.tier

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.BiologicalSex.MALE
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.set
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TierCalculatorTest {
    private val calculator = TierCalculator()

    private fun evaluate(sets: List<PerformedSet>) = calculator.evaluate(MALE, sets, EXERCISES, NOW)

    private fun chest(sets: List<PerformedSet>) = evaluate(sets).muscles.getValue(MuscleGroup.CHEST)

    /** Ten effective bench sets a week for eight weeks, at the MASTER standard. */
    private val masterBlock = (0 until 8).flatMap { week ->
        List(10) { set(BENCH, weightKg = 156.0, reps = 1, at = daysAgo(week * 7 + 1)) }
    }

    @Test
    fun `a new user is unranked everywhere`() {
        val report = evaluate(emptyList())

        assertEquals(TierRank.UNRANKED, report.global)
        assertEquals(MuscleGroup.entries.toSet(), report.muscles.keys)
        assertTrue(report.muscles.values.all { it.rank == TierRank.UNRANKED && it.strengthIndex == null })
    }

    @Test
    fun `full volume and consistency keep the whole strength index`() {
        val chest = chest(masterBlock)

        assertEquals(Tier.MASTER, chest.rank.tier)
        assertEquals(1.0, chest.rank.score, 1e-4)
        assertEquals(10.0, chest.weeklySets, 1e-9)
        assertEquals(1.0, chest.consistency, 1e-9)
    }

    @Test
    fun `one isolated lift is discounted for missing volume and consistency`() {
        val chest = chest(listOf(set(BENCH, weightKg = 156.0, reps = 1, at = daysAgo(1))))

        assertEquals(1.0, chest.strengthIndex!!, 1e-9)
        assertEquals(0.803, chest.rank.score, 1e-3)
        assertEquals(Tier.DIAMOND, chest.rank.tier)
    }

    @Test
    fun `volume and consistency never raise a rank above strength`() {
        val junkVolume = List(200) { set(BENCH, weightKg = 40.0, reps = 5, at = daysAgo(it % 56)) }
        val chest = chest(junkVolume)

        assertTrue(chest.rank.score <= chest.strengthIndex!! + 1e-4)
        assertEquals(Tier.BRONZE, chest.rank.tier)
    }

    @Test
    fun `the best set defines strength`() {
        val best = set(BENCH, weightKg = 120.0, reps = 3, at = daysAgo(20))
        val worse = set(BENCH, weightKg = 60.0, reps = 5, at = daysAgo(1))

        assertEquals(chest(listOf(best)).strengthIndex, chest(listOf(worse, best)).strengthIndex)
    }

    @Test
    fun `secondary work adds volume but does not rank the muscle`() {
        val triceps = evaluate(masterBlock).muscles.getValue(MuscleGroup.TRICEPS)

        assertEquals(TierRank.UNRANKED, triceps.rank)
        assertEquals(5.0, triceps.weeklySets, 1e-9)
    }

    @Test
    fun `sets far from failure prove strength but add no volume`() {
        val chest = chest(listOf(set(BENCH, weightKg = 100.0, reps = 5, rir = 6, at = daysAgo(1))))

        assertTrue(chest.strengthIndex!! > 0.0)
        assertEquals(0.0, chest.weeklySets)
        assertEquals(0.0, chest.consistency)
    }

    @Test
    fun `a lift expires after twelve weeks`() {
        val limit = NOW.minus(Duration.ofDays(84))
        val lastValid = set(BENCH, weightKg = 100.0, reps = 5, at = limit)
        val expired = set(BENCH, weightKg = 100.0, reps = 5, at = limit.minusSeconds(1))

        assertEquals(Tier.UNRANKED, chest(listOf(expired)).rank.tier)
        assertTrue(chest(listOf(lastValid)).rank.tier > Tier.UNRANKED)
    }

    @Test
    fun `a set dated in the future counts as just performed`() {
        val future = set(BENCH, weightKg = 100.0, reps = 5, at = NOW.plusSeconds(3600))
        val present = set(BENCH, weightKg = 100.0, reps = 5, at = NOW)

        assertEquals(chest(listOf(present)), chest(listOf(future)))
    }

    @Test
    fun `past ranks do not change when body weight changes later`() {
        val whenLight = set(BENCH, weightKg = 100.0, reps = 5, bodyWeightKg = 70.0, at = daysAgo(10))
        val nowHeavier = set(BENCH, weightKg = 60.0, reps = 5, bodyWeightKg = 90.0, at = daysAgo(1))

        assertEquals(chest(listOf(whenLight)).strengthIndex, chest(listOf(whenLight, nowHeavier)).strengthIndex)
    }

    @Test
    fun `sets of deleted exercises are ignored`() {
        val orphan = set(BENCH.copy(id = "deleted"), weightKg = 100.0, reps = 5)

        assertEquals(TierRank.UNRANKED, evaluate(listOf(orphan)).global)
    }

    @Test
    fun `custom exercises without a standard add volume only`() {
        val biceps = evaluate(listOf(set(CUSTOM_CURL, weightKg = 30.0, reps = 10))).muscles.getValue(MuscleGroup.BICEPS)

        assertNull(biceps.strengthIndex)
        assertEquals(0.25, biceps.weeklySets, 1e-9)
    }

    @Test
    fun `the global rank averages every muscle and rewards balance`() {
        val chestOnly = evaluate(masterBlock)
        val withBack = evaluate(masterBlock + set(PULL_UP, weightKg = 40.0, reps = 5, at = daysAgo(1)))

        assertEquals(1.0 / MuscleGroup.entries.size, chestOnly.global.score, 1e-4)
        assertEquals(Tier.BRONZE, chestOnly.global.tier)
        assertTrue(withBack.global.score > chestOnly.global.score)
    }

    @Test
    fun `the result does not depend on the order of the history`() {
        assertEquals(evaluate(masterBlock), evaluate(masterBlock.reversed()))
    }
}
