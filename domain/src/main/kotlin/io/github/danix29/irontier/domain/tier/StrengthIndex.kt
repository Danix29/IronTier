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
    fun of(set: PerformedSet, exercise: Exercise, sex: BiologicalSex, bodyScale: Double = 1.0): Double? =
        when (val standard = exercise.standard) {
            null -> null
            is StrengthStandard.RelativeLoad -> if (set.reps == 0) null else relativeLoad(set, exercise, standard, sex, bodyScale)
            is StrengthStandard.Repetitions -> if (set.reps == 0) null else set.reps.toDouble() / standard.master(sex)
            is StrengthStandard.HoldTime ->
                if (set.durationSeconds == 0) null else set.durationSeconds.toDouble() / standard.masterSeconds
        }

    private fun relativeLoad(
        set: PerformedSet,
        exercise: Exercise,
        standard: StrengthStandard.RelativeLoad,
        sex: BiologicalSex,
        bodyScale: Double,
    ): Double {
        val load = set.weightKg + exercise.bodyweightFraction * set.bodyWeightKg
        return ofOneRepMax(OneRepMax.epley(load, set.reps, set.rir), set.bodyWeightKg * bodyScale, standard, sex)
    }

    /** @param bodyWeightKg weight to compare with: the real one or, when lean mass is known, the one it corresponds to. */
    fun ofOneRepMax(
        oneRepMaxKg: Double,
        bodyWeightKg: Double,
        standard: StrengthStandard.RelativeLoad,
        sex: BiologicalSex,
    ): Double = oneRepMaxKg / masterOneRepMaxKg(bodyWeightKg, standard, sex)

    /** One-repetition maximum that earns the MASTER tier. */
    fun masterOneRepMaxKg(bodyWeightKg: Double, standard: StrengthStandard.RelativeLoad, sex: BiologicalSex): Double {
        val reference = referenceBodyWeightKg(sex)
        val scaledBodyWeight = reference * (bodyWeightKg / reference).pow(ALLOMETRIC_EXPONENT)
        return scaledBodyWeight * standard.anchor.masterRatio(sex) * standard.proportion
    }

    private fun referenceBodyWeightKg(sex: BiologicalSex): Double = when (sex) {
        BiologicalSex.MALE -> 80.0
        BiologicalSex.FEMALE -> 65.0
    }
}
