package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.tier.OneRepMax

/** Whether [set] beats the best estimated one-repetition maximum of [previous] sets. A first time never does. */
fun isPersonalRecord(set: PerformedSet, previous: List<PerformedSet>, exercise: Exercise): Boolean {
    val current = set.oneRepMax(exercise) ?: return false
    val best = previous.filter { it.exerciseId == exercise.id }.mapNotNull { it.oneRepMax(exercise) }.maxOrNull() ?: return false
    return current > best + ROUNDING_KG
}

private fun PerformedSet.oneRepMax(exercise: Exercise): Double? {
    val load = weightKg + exercise.bodyweightFraction * bodyWeightKg
    return if (reps == 0 || load == 0.0) null else OneRepMax.epley(load, reps, rir)
}

private const val ROUNDING_KG = 0.01
