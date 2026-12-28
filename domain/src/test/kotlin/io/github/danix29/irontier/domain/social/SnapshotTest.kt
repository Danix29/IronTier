package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.TODAY
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.MuscleGroup.BICEPS
import io.github.danix29.irontier.domain.model.MuscleGroup.CHEST
import io.github.danix29.irontier.domain.model.MuscleGroup.LATS
import io.github.danix29.irontier.domain.model.MuscleGroup.QUADS
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.set
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.tier.TierRank
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneOffset

class SnapshotTest {
    private val factory = SnapshotFactory(TierCalculator(), ZoneOffset.UTC)

    private fun snapshot(
        vararg sets: PerformedSet,
        hideBodyWeight: Boolean = true,
        verifiedDays: List<LocalDate> = emptyList(),
    ) = factory.create(profile(weightKg = 78.5), sets.toList(), EXERCISES, verifiedDays, hideBodyWeight, NOW)

    @Test
    fun `privacy is on by default`() {
        val privacy = SocialPrivacy()

        assertTrue(privacy.hideBodyWeight)
        assertTrue(privacy.hideLocation)
        assertFalse(privacy.sharePhotos)
        assertFalse(privacy.invisible)
    }

    @Test
    fun `the body weight only leaves the phone when the user allows it`() {
        assertNull(snapshot().bodyWeightKg)
        assertEquals(78.5, snapshot(hideBodyWeight = false).bodyWeightKg)
    }

    @Test
    fun `only ranked muscles are shared`() {
        val snapshot = snapshot(set(BENCH, weightKg = 100.0, reps = 5, at = daysAgo(1)))

        assertEquals(setOf(CHEST), snapshot.muscleScores.keys)
    }

    @Test
    fun `without lifts there is no global score`() {
        assertNull(snapshot().globalScore)
    }

    @Test
    fun `effective sets are counted from Monday, secondary muscles included`() {
        val snapshot = snapshot(
            set(BENCH, weightKg = 80.0, reps = 8, at = NOW),
            set(BENCH, weightKg = 80.0, reps = 8, rir = 6, at = NOW), // Too easy to count.
            set(PULL_UP, reps = 8, at = NOW),
            set(PULL_UP, reps = 8, at = daysAgo(1)), // Sunday belongs to last week.
        )

        assertEquals(TODAY, snapshot.weekStart)
        assertEquals(1.0, snapshot.weeklySets[CHEST])
        assertEquals(1.0, snapshot.weeklySets[LATS])
        assertEquals(0.5, snapshot.weeklySets[BICEPS])
        assertNull(snapshot.weeklySets[QUADS])
    }

    @Test
    fun `the streak uses the training days of the profile`() {
        val snapshot = snapshot(verifiedDays = (4L..7L).map { TODAY.minusDays(it) })

        assertEquals(Streak(weeks = 1, daysThisWeek = 0, target = 4), snapshot.streak)
    }

    @Test
    fun `scores lose precision when the body weight is hidden`() {
        assertEquals(0.54, coarseScore(0.5599), 1e-9)
        assertEquals(0.56, coarseScore(0.56), 1e-9)
        assertEquals(0.0, coarseScore(0.01), 1e-9)
    }

    @Test
    fun `losing precision never changes a tier`() {
        for (tier in Tier.entries.filter { it != Tier.UNRANKED }) {
            assertEquals(tier, TierRank.ofScore(coarseScore(tier.minScore)).tier)
            assertEquals(tier, TierRank.ofScore(coarseScore(tier.minScore + 0.001)).tier)
        }
    }

    @Test
    fun `hidden body weight applies to muscles, global score and records alike`() {
        val lift = set(BENCH.copy(id = "bench_press"), weightKg = 100.0, reps = 5, at = daysAgo(1), bodyWeightKg = 78.5)
        val exercises = mapOf("bench_press" to BENCH.copy(id = "bench_press"))
        fun create(hide: Boolean) = factory.create(profile(), listOf(lift), exercises, emptyList(), hide, NOW)
        val exact = create(hide = false)
        val hidden = create(hide = true)

        assertEquals(coarseScore(exact.records.single().score), hidden.records.single().score)
        assertEquals(coarseScore(exact.muscleScores.getValue(CHEST)), hidden.muscleScores.getValue(CHEST))
        assertEquals(coarseScore(exact.globalScore!!), hidden.globalScore)
        assertTrue(exact.records.single().score != hidden.records.single().score)
    }
}
