package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierReport

/** Weekly hard sets per muscle, always within 10-20. */
class VolumePlanner {
    fun weeklyTargets(profile: UserProfile, tiers: TierReport?): Map<MuscleGroup, Int> {
        val base = when (profile.experience) {
            ExperienceLevel.BEGINNER -> 10
            ExperienceLevel.INTERMEDIATE -> 14
            ExperienceLevel.ADVANCED -> 18
        }
        val goalAdjustment = if (profile.goal == TrainingGoal.STRENGTH) -STRENGTH_REDUCTION else 0
        val lagging = laggingMuscles(tiers)
        return MuscleGroup.entries.associateWith { muscle ->
            val extra = if (muscle in lagging) LAGGING_BONUS else 0
            (base + goalAdjustment + extra).coerceIn(MIN_WEEKLY_SETS, MAX_WEEKLY_SETS)
        }
    }

    /** Muscles without data are not lagging, just unknown. */
    private fun laggingMuscles(tiers: TierReport?): Set<MuscleGroup> {
        val scores = tiers?.muscles.orEmpty()
            .filterValues { it.rank.tier != Tier.UNRANKED }
            .mapValues { it.value.rank.score }
        val threshold = scores.values.average() * LAGGING_RATIO
        return scores.filterValues { it < threshold }.keys
    }

    companion object {
        const val MIN_WEEKLY_SETS = 10
        const val MAX_WEEKLY_SETS = 20
        private const val STRENGTH_REDUCTION = 4
        private const val LAGGING_BONUS = 2
        private const val LAGGING_RATIO = 0.85
    }
}
