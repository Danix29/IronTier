package io.github.danix29.irontier.domain.tier

import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.StrengthStandard
import kotlin.math.pow

/** Performance as a fraction of the exercise's MASTER standard. */
object StrengthIndex {
    /**
     * Strength grows with roughly the 2/3 power of body mass (muscle cross-section), not linearly.
     * At the reference weight the scaled load equals the plain load-to-body-weight ratio.
     */
    private const val ALLOMETRIC_EXPONENT = 2.0 / 3.0

    /** Null when the exercise has no standard or the set was recorded in another unit. */
    fun of(set: PerformedSet, exercise: Exercise, sex: BiologicalSex): Double? =
        when (val standard = exercise.standard) {
            null -> null
            is StrengthStandard.RelativeLoad -> if (set.reps == 0) null else relativeLoad(set, exercise, standard, sex)
            is StrengthStandard.Repetitions -> if (set.reps == 0) null else set.reps.toDouble() / standard.master(sex)
            is StrengthStandard.HoldTime ->
                if (set.durationSeconds == 0) null else set.durationSeconds.toDouble() / standard.masterSeconds
        }

    private fun relativeLoad(
        set: PerformedSet,
        exercise: Exercise,
        standard: StrengthStandard.RelativeLoad,
        sex: BiologicalSex,
    ): Double {
        val load = set.weightKg + exercise.bodyweightFraction * set.bodyWeightKg
        val oneRepMax = OneRepMax.epley(load, set.reps, set.rir)
        val reference = referenceBodyWeightKg(sex)
        val scaledBodyWeight = reference * (set.bodyWeightKg / reference).pow(ALLOMETRIC_EXPONENT)
        return oneRepMax / scaledBodyWeight / (standard.anchor.masterRatio(sex) * standard.proportion)
    }

    private fun referenceBodyWeightKg(sex: BiologicalSex): Double = when (sex) {
        BiologicalSex.MALE -> 80.0
        BiologicalSex.FEMALE -> 65.0
    }

    private fun StrengthStandard.Repetitions.master(sex: BiologicalSex): Int = when (sex) {
        BiologicalSex.MALE -> masterMale
        BiologicalSex.FEMALE -> masterFemale
    }
}
