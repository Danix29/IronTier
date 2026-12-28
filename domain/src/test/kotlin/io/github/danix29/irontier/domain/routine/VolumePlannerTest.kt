package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.tier.MuscleTier
import io.github.danix29.irontier.domain.tier.TierRank
import io.github.danix29.irontier.domain.tier.TierReport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VolumePlannerTest {
    private val planner = VolumePlanner()

    private fun report(scores: Map<MuscleGroup, Double>) = TierReport(
        global = TierRank.UNRANKED,
        muscles = MuscleGroup.entries.associateWith { MuscleTier(TierRank.ofScore(scores[it]), scores[it], 0.0, 0.0) },
    )

    @Test
    fun `volume grows with experience`() {
        val volumes = ExperienceLevel.entries.map { planner.weeklyTargets(profile(experience = it), null).getValue(MuscleGroup.CHEST) }

        assertEquals(listOf(10, 14, 18), volumes)
    }

    @Test
    fun `every target stays within the evidence range`() {
        val weakChest = report(MuscleGroup.entries.associateWith { if (it == MuscleGroup.CHEST) 0.1 else 0.9 })
        for (experience in ExperienceLevel.entries) for (goal in TrainingGoal.entries) for (tiers in listOf(null, weakChest)) {
            val targets = planner.weeklyTargets(profile(experience = experience, goal = goal), tiers)
            assertEquals(MuscleGroup.entries.toSet(), targets.keys)
            assertTrue(targets.values.all { it in 10..20 }, "$targets")
        }
    }

    @Test
    fun `strength trades volume for intensity`() {
        assertEquals(10, planner.weeklyTargets(profile(goal = TrainingGoal.STRENGTH), null).getValue(MuscleGroup.CHEST))
    }

    @Test
    fun `muscles lagging behind the average get extra volume`() {
        val targets = planner.weeklyTargets(
            profile(),
            report(MuscleGroup.entries.associateWith { if (it == MuscleGroup.CHEST) 0.4 else 0.8 }),
        )

        assertEquals(16, targets.getValue(MuscleGroup.CHEST))
        assertEquals(14, targets.getValue(MuscleGroup.QUADS))
    }

    @Test
    fun `missing data is not treated as a weakness`() {
        val targets = planner.weeklyTargets(profile(), report(mapOf(MuscleGroup.CHEST to 0.8, MuscleGroup.LATS to 0.8)))

        assertTrue(targets.values.all { it == 14 })
    }
}
