package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.tier.TierReport
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class AnatomyMap(val tiers: TierReport, val recovery: Map<MuscleGroup, MuscleRecovery>)

/** Emits null until there is a profile, then again on every change. */
class ObserveAnatomyMap(
    private val profiles: ProfileRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val baselines: BaselineRepository,
    private val tierCalculator: TierCalculator,
    private val recoveryCalculator: RecoveryCalculator,
    private val clock: Clock,
) {
    operator fun invoke(): Flow<AnatomyMap?> = combine(
        profiles.profile,
        exercises.exercises,
        workouts.setsSince(clock.instant() - TierCalculator.STRENGTH_WINDOW),
        baselines.marks,
    ) { profile, exercises, sets, marks ->
        if (profile == null) return@combine null
        val now = clock.instant()
        val exercisesById = exercises.associateBy { it.id }
        AnatomyMap(
            tiers = tierCalculator.evaluate(profile, sets, exercisesById, now, marks),
            recovery = recoveryCalculator.evaluate(sets, exercisesById, now),
        )
    }
}
