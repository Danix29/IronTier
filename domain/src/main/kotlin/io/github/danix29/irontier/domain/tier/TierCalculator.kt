package io.github.danix29.irontier.domain.tier

import io.github.danix29.irontier.domain.body.BaselineEvaluator
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import java.time.Duration
import java.time.Instant

/**
 * @property strengthIndex best recent lift as a fraction of the MASTER standard; null without a rankable lift.
 * @property weeklySets average effective sets per week over the last four weeks.
 * @property consistency share of the last eight weeks in which the muscle was trained.
 */
data class MuscleTier(
    val rank: TierRank,
    val strengthIndex: Double?,
    val weeklySets: Double,
    val consistency: Double,
)

/** Strength known without having trained it here, as a fraction of the MASTER standard. */
data class BaselineStrength(val exercise: Exercise, val index: Double)

data class TierReport(val global: TierRank, val muscles: Map<MuscleGroup, MuscleTier>)

/**
 * Ranks each muscle by strength, discounted by up to 20 % when volume or consistency are missing.
 * They can only discount, so junk volume never buys a tier. The weights are an own design choice.
 */
class TierCalculator {
    /** With the marks and the body composition of the user, so that muscles are ranked from the first day. */
    fun evaluate(
        profile: UserProfile,
        sets: List<PerformedSet>,
        exercises: Map<String, Exercise>,
        now: Instant,
        marks: List<BaselineMark>,
    ): TierReport = evaluate(
        sex = profile.sex,
        sets = sets,
        exercises = exercises,
        now = now,
        baselines = BaselineEvaluator.strengths(marks, exercises, profile, now),
        bodyScale = BodyComposition.strengthScale(profile),
    )

    fun evaluate(
        sex: BiologicalSex,
        sets: List<PerformedSet>,
        exercises: Map<String, Exercise>,
        now: Instant,
        baselines: List<BaselineStrength> = emptyList(),
        bodyScale: Double = 1.0,
    ): TierReport {
        val history = sets.mapNotNull { set ->
            val exercise = exercises[set.exerciseId] ?: return@mapNotNull null
            val age = Duration.between(set.completedAt, now).coerceAtLeast(Duration.ZERO)
            if (age > STRENGTH_WINDOW) null else DatedSet(set, exercise, age)
        }
        val muscles = MuscleGroup.entries.associateWith { rankMuscle(it, history, sex, baselines, bodyScale) }
        val isUnranked = muscles.values.all { it.rank.tier == Tier.UNRANKED }
        val global = if (isUnranked) TierRank.UNRANKED else TierRank.ofScore(muscles.values.map { it.rank.score }.average())
        return TierReport(global, muscles)
    }

    private fun rankMuscle(
        muscle: MuscleGroup,
        history: List<DatedSet>,
        sex: BiologicalSex,
        baselines: List<BaselineStrength>,
        bodyScale: Double,
    ): MuscleTier {
        val known = baselines.filter { muscle in it.exercise.primaryMuscles }.map { it.index }
        val strengthIndex = history
            .filter { muscle in it.exercise.primaryMuscles }
            .mapNotNull { StrengthIndex.of(it.set, it.exercise, sex, bodyScale) }
            .plus(known)
            .maxOrNull()

        val setsByWeek = DoubleArray(CONSISTENCY_WEEKS)
        for (entry in history) {
            val week = (entry.age.toDays() / DAYS_PER_WEEK).toInt()
            if (entry.set.isEffective && week < CONSISTENCY_WEEKS) {
                setsByWeek[week] += entry.exercise.stimulus[muscle] ?: 0.0
            }
        }
        val weeklySets = setsByWeek.take(VOLUME_WEEKS).average()
        val consistency = setsByWeek.count { it >= MIN_WEEKLY_SETS } / CONSISTENCY_WEEKS.toDouble()

        val score = strengthIndex?.let {
            val volume = (weeklySets / OPTIMAL_WEEKLY_SETS).coerceAtMost(1.0)
            it * (STRENGTH_WEIGHT + VOLUME_WEIGHT * volume + CONSISTENCY_WEIGHT * consistency)
        }
        return MuscleTier(TierRank.ofScore(score), strengthIndex, weeklySets, consistency)
    }

    private data class DatedSet(val set: PerformedSet, val exercise: Exercise, val age: Duration)

    companion object {
        /** Older sets never affect the result, so callers need not load them. */
        val STRENGTH_WINDOW: Duration = Duration.ofDays(84)
        private const val DAYS_PER_WEEK = 7
        private const val VOLUME_WEEKS = 4
        private const val CONSISTENCY_WEEKS = 8
        private const val OPTIMAL_WEEKLY_SETS = 10.0
        private const val MIN_WEEKLY_SETS = 2.0
        private const val STRENGTH_WEIGHT = 0.80
        private const val VOLUME_WEIGHT = 0.12
        private const val CONSISTENCY_WEIGHT = 0.08
    }
}
