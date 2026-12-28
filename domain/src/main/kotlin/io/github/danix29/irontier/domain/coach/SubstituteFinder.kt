package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.MovementPattern
import io.github.danix29.irontier.domain.gym.TrainingTimeAdvisor
import io.github.danix29.irontier.domain.model.Exercise

/** Finds exercises that do the same job: same movement first, then same muscles and same resistance profile. */
object SubstituteFinder {
    /**
     * Equivalents that can be done in this gym, best first.
     *
     * @param taken exercises already in the routine.
     * @param pattern accepts any exercise of this movement instead, even if other muscles lead it.
     * @param isAllowed extra conditions of whoever asks.
     */
    fun find(
        exercise: Exercise,
        context: CoachContext,
        taken: Set<String> = emptySet(),
        pattern: MovementPattern? = null,
        isAllowed: (Exercise, ExerciseTraits) -> Boolean = { _, _ -> true },
    ): List<Exercise> {
        val traits = ExerciseTraits.of(exercise)
        return context.catalog.values
            .asSequence()
            .filter { it.id != exercise.id && it.id !in taken && it.id !in ExerciseTraits.LADDER_STEPS }
            .filter { it.minExperience <= context.profile.experience && it.equipment in context.equipment }
            .map { it to ExerciseTraits.of(it) }
            .filter { (_, other) -> context.gym.has(other.station) }
            .filter { (candidate, other) ->
                if (pattern == null) isEquivalent(exercise, traits, candidate, other) else exercise.mechanic == candidate.mechanic && other.pattern == pattern
            }
            .filter { (candidate, other) -> isAllowed(candidate, other) }
            .sortedWith(
                compareByDescending<Pair<Exercise, ExerciseTraits>> { (candidate, other) ->
                    similarity(exercise, traits, candidate, other) - queue(context, other)
                }.thenBy { it.first.id },
            )
            .map { it.first }
            .toList()
    }

    private fun isEquivalent(exercise: Exercise, traits: ExerciseTraits, other: Exercise, otherTraits: ExerciseTraits): Boolean {
        if (exercise.mechanic != other.mechanic) return false
        val sharesMuscles = exercise.primaryMuscles.any { it in other.primaryMuscles }
        return traits.pattern == otherTraits.pattern && sharesMuscles ||
            sharesMuscles && family(traits.pattern) == family(otherTraits.pattern)
    }

    private fun similarity(exercise: Exercise, traits: ExerciseTraits, other: Exercise, otherTraits: ExerciseTraits): Double {
        val muscles = exercise.primaryMuscles
        val shared = muscles.count { it in other.primaryMuscles }.toDouble() / (muscles + other.primaryMuscles).size
        val pattern = if (traits.pattern == otherTraits.pattern) 3.0 else 0.0
        val profile = if (traits.profile == otherTraits.profile) 1.5 else 0.0
        val demand = kotlin.math.abs(traits.neuralDemand - otherTraits.neuralDemand) * 0.3
        val loadable = if (traits.ratio != null && otherTraits.ratio == null) 1.5 else 0.0
        return pattern + 3 * shared + profile - demand - loadable
    }

    private fun queue(context: CoachContext, traits: ExerciseTraits): Double =
        2 * TrainingTimeAdvisor.wait(context.gym, traits.station, context.occupancy ?: 0)

    /** Patterns that can stand in for each other when nothing closer is available. */
    private fun family(pattern: MovementPattern): Int = when (pattern) {
        MovementPattern.HORIZONTAL_PUSH, MovementPattern.VERTICAL_PUSH -> 0
        MovementPattern.HORIZONTAL_PULL, MovementPattern.VERTICAL_PULL -> 1
        MovementPattern.SQUAT, MovementPattern.SINGLE_LEG -> 2
        MovementPattern.HINGE, MovementPattern.HIP_EXTENSION -> 3
        else -> FAMILIES + pattern.ordinal
    }

    private const val FAMILIES = 10
}
