package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.tier.TierRank
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor

/** What leaves the phone. The defaults share as little as possible. */
data class SocialPrivacy(
    val hideBodyWeight: Boolean = true,
    val hideLocation: Boolean = true,
    val sharePhotos: Boolean = false,
    /** Pauses everything that would be sent. The local history is not affected. */
    val invisible: Boolean = false,
)

/**
 * What friends see of a user.
 *
 * @property muscleScores only ranked muscles.
 * @property weeklySets effective sets since [weekStart].
 * @property bodyWeightKg null when hidden.
 */
data class SocialSnapshot(
    val globalScore: Double?,
    val muscleScores: Map<MuscleGroup, Double>,
    val weeklySets: Map<MuscleGroup, Double>,
    val weekStart: LocalDate,
    val streak: Streak,
    val records: List<StrengthRecord>,
    val bodyWeightKg: Double?,
)

class SnapshotFactory(private val tiers: TierCalculator, private val zone: ZoneId) {
    /** @param sets those of the last [TierCalculator.STRENGTH_WINDOW]. */
    fun create(
        profile: UserProfile,
        sets: List<PerformedSet>,
        exercises: Map<String, Exercise>,
        verifiedDays: List<LocalDate>,
        hideBodyWeight: Boolean,
        now: Instant,
    ): SocialSnapshot {
        val report = tiers.evaluate(profile.sex, sets, exercises, now)
        val today = now.atZone(zone).toLocalDate()
        val weekStart = today.weekStart()
        val publish: (Double) -> Double = if (hideBodyWeight) ::coarseScore else { score -> score }
        return SocialSnapshot(
            globalScore = report.global.takeIf { it.tier != Tier.UNRANKED }?.score?.let(publish),
            muscleScores = report.muscles.filterValues { it.rank.tier != Tier.UNRANKED }.mapValues { publish(it.value.rank.score) },
            weeklySets = weeklySets(sets.filter { it.completedAt.atZone(zone).toLocalDate() >= weekStart }, exercises),
            weekStart = weekStart,
            streak = Streak.of(verifiedDays, profile.trainingDaysPerWeek, today),
            records = StrengthRecord.best(sets, exercises, profile.sex).map { it.copy(score = publish(it.score)) },
            bodyWeightKg = profile.weightKg.takeUnless { hideBodyWeight },
        )
    }

    private fun weeklySets(sets: List<PerformedSet>, exercises: Map<String, Exercise>): Map<MuscleGroup, Double> =
        sets.filter { it.isEffective }
            .flatMap { exercises[it.exerciseId]?.stimulus.orEmpty().entries }
            .groupingBy { it.key }
            .fold(0.0) { total, stimulus -> total + stimulus.value }
}

/**
 * Score with less precision. Knowing the kilos of a set and its exact relative strength, anyone could work out the
 * body weight; rounding leaves a range of several kilos instead. It never drops a tier.
 */
fun coarseScore(score: Double): Double {
    val floor = floor(score * COARSE_STEPS + ROUNDING) / COARSE_STEPS
    return floor.coerceAtLeast(TierRank.ofScore(score).tier.minScore)
}

private const val COARSE_STEPS = 50
private const val ROUNDING = 1e-9
