package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import java.time.Duration
import java.time.Instant

/** @property range repetitions, or seconds for timed exercises. */
data class SetTarget(val range: IntRange, val rir: Int) {
    init {
        require(!range.isEmpty() && range.first > 0) { "range must be positive and not empty, was $range" }
        require(rir in PerformedSet.RIR_RANGE) { "rir out of range: $rir" }
    }
}

enum class ProgressionDecision { CALIBRATE, INCREASE_LOAD, ADD_REPS, HOLD, DELOAD, RESUME }

/**
 * @property weightKg external load; null until the user has found a starting weight.
 * @property targetAmount repetitions, or seconds for timed exercises.
 */
data class ProgressionSuggestion(val weightKg: Double?, val targetAmount: Int, val decision: ProgressionDecision)

/** Double progression: fill the repetition range first, then add load. */
class ProgressionEngine {
    fun suggest(
        exercise: Exercise,
        target: SetTarget,
        history: List<PerformedSet>,
        now: Instant,
    ): ProgressionSuggestion {
        val sessions = history
            .filter { it.exerciseId == exercise.id && it.amountIn(exercise) > 0 }
            .groupBy { it.sessionId }
            .values
            .map { WorkingSession.of(it, exercise) }
            .sortedBy { it.endedAt }
        val last = sessions.lastOrNull() ?: return calibrate(exercise, target)
        val previous = sessions.getOrNull(sessions.lastIndex - 1)

        val weight = last.weightKg
        return when {
            Duration.between(last.endedAt, now) > LONG_BREAK ->
                ProgressionSuggestion(reduced(weight), target.range.first, ProgressionDecision.RESUME)

            last.lowestAmount < target.range.first -> {
                val failedTwice = previous != null &&
                    previous.lowestAmount < target.range.first &&
                    previous.weightKg <= weight
                if (failedTwice) {
                    ProgressionSuggestion(reduced(weight), target.range.first, ProgressionDecision.DELOAD)
                } else {
                    ProgressionSuggestion(weight, target.range.first, ProgressionDecision.HOLD)
                }
            }

            last.lowestAmount < target.range.last ->
                ProgressionSuggestion(weight, last.lowestAmount + amountStep(exercise), ProgressionDecision.ADD_REPS)

            last.lowestRir < target.rir ->
                ProgressionSuggestion(weight, target.range.last, ProgressionDecision.HOLD)

            exercise.loadType == LoadType.DURATION ->
                ProgressionSuggestion(weight, last.lowestAmount + amountStep(exercise), ProgressionDecision.ADD_REPS)

            else ->
                ProgressionSuggestion(increased(weight, exercise), target.range.first, ProgressionDecision.INCREASE_LOAD)
        }
    }

    private fun calibrate(exercise: Exercise, target: SetTarget): ProgressionSuggestion {
        val weight = if (exercise.loadType == LoadType.EXTERNAL) null else 0.0
        return ProgressionSuggestion(weight, target.range.first, ProgressionDecision.CALIBRATE)
    }

    private fun amountStep(exercise: Exercise): Int =
        if (exercise.loadType == LoadType.DURATION) SECONDS_STEP else 1

    /** Rule R056: lower body compounds climb twice as fast. */
    private fun increased(weightKg: Double, exercise: Exercise): Double {
        val isLowerCompound = exercise.mechanic == Mechanic.COMPOUND && exercise.primaryMuscles.any { it in LOWER_BODY }
        val steps = if (isLowerCompound) 2 else 1
        return loadableWeightKg(weightKg + loadStepKg(weightKg) * steps)
    }

    private fun reduced(weightKg: Double): Double =
        if (weightKg == 0.0) 0.0 else loadableWeightKg(weightKg * REDUCTION_FACTOR)

    /** The sets done with the heaviest load of a session; lighter back-off sets are left out. */
    private data class WorkingSession(
        val weightKg: Double,
        val lowestAmount: Int,
        val lowestRir: Int,
        val endedAt: Instant,
    ) {
        companion object {
            fun of(sets: List<PerformedSet>, exercise: Exercise): WorkingSession {
                val weight = sets.maxOf { it.weightKg }
                val working = sets.filter { it.weightKg == weight }
                return WorkingSession(
                    weightKg = weight,
                    lowestAmount = working.minOf { it.amountIn(exercise) },
                    lowestRir = working.minOf { it.rir },
                    endedAt = sets.maxOf { it.completedAt },
                )
            }
        }
    }

    private companion object {
        val LONG_BREAK: Duration = Duration.ofDays(21)
        val LOWER_BODY = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.LOWER_BACK)
        const val REDUCTION_FACTOR = 0.9
        const val SECONDS_STEP = 5

        fun PerformedSet.amountIn(exercise: Exercise): Int =
            if (exercise.loadType == LoadType.DURATION) durationSeconds else reps
    }
}
