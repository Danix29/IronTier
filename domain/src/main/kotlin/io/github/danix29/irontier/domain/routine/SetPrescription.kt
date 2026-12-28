package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile

/** Repetitions, effort and rest that suit an exercise. Shared by the generator and by exercises added by hand. */
object SetPrescription {
    private const val DEFAULT_SETS = 3

    fun defaultFor(exercise: Exercise, profile: UserProfile): RoutineExercise =
        RoutineExercise(exercise.id, DEFAULT_SETS, targetFor(exercise, profile), restSeconds(exercise, profile.goal))

    fun targetFor(exercise: Exercise, profile: UserProfile): SetTarget {
        val isCompound = exercise.mechanic == Mechanic.COMPOUND
        val base = when {
            exercise.loadType == LoadType.DURATION -> SetTarget(30..60, rir = 2)
            // Too light for low repetitions, so they work through proximity to failure instead.
            exercise.standard is StrengthStandard.Repetitions -> SetTarget(8..20, rir = 2)
            else -> when (profile.goal) {
                TrainingGoal.STRENGTH -> if (isCompound) SetTarget(3..6, rir = 2) else SetTarget(8..12, rir = 2)
                TrainingGoal.HYPERTROPHY -> if (isCompound) SetTarget(6..10, rir = 2) else SetTarget(10..15, rir = 1)
                TrainingGoal.RECOMPOSITION -> if (isCompound) SetTarget(8..12, rir = 2) else SetTarget(12..15, rir = 2)
            }
        }
        return if (profile.experience == ExperienceLevel.BEGINNER) base.copy(rir = base.rir + 1) else base
    }

    fun restSeconds(exercise: Exercise, goal: TrainingGoal): Int = when {
        exercise.mechanic == Mechanic.ISOLATION -> 75
        goal == TrainingGoal.STRENGTH -> 180
        else -> 120
    }
}
