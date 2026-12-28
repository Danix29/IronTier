package io.github.danix29.irontier.domain.body

import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.UserProfile
import kotlin.math.log10
import kotlin.math.pow

/** Tape measurements in centimetres. The hip is only needed for women. */
data class BodyMeasurements(val neckCm: Double, val waistCm: Double, val hipCm: Double? = null) {
    init {
        require(neckCm in NECK_RANGE_CM) { "neckCm must be in $NECK_RANGE_CM, was $neckCm" }
        require(waistCm in WAIST_RANGE_CM) { "waistCm must be in $WAIST_RANGE_CM, was $waistCm" }
        require(hipCm == null || hipCm in HIP_RANGE_CM) { "hipCm must be in $HIP_RANGE_CM, was $hipCm" }
    }

    companion object {
        val NECK_RANGE_CM = 20.0..70.0
        val WAIST_RANGE_CM = 40.0..200.0
        val HIP_RANGE_CM = 50.0..200.0
    }
}

object BodyFatEstimator {
    /**
     * US Navy circumference method (Hodgdon and Beckett, 1984) in its metric form. Its typical error is 3-4 points.
     * Null when a measurement is missing or they make no sense together.
     */
    fun navy(sex: BiologicalSex, heightCm: Double, measurements: BodyMeasurements): Double? {
        val density = when (sex) {
            BiologicalSex.MALE -> {
                val girth = (measurements.waistCm - measurements.neckCm).takeIf { it > 0 } ?: return null
                1.0324 - 0.19077 * log10(girth) + 0.15456 * log10(heightCm)
            }
            BiologicalSex.FEMALE -> {
                val hip = measurements.hipCm ?: return null
                val girth = (measurements.waistCm + hip - measurements.neckCm).takeIf { it > 0 } ?: return null
                1.29579 - 0.35004 * log10(girth) + 0.22100 * log10(heightCm)
            }
        }
        return (495 / density - 450).takeIf { it in UserProfile.BODY_FAT_RANGE }
    }
}

enum class BodyFatSource { MEASURED, NAVY }

/** @property normalizedFfmi FFMI as if the person were 1.80 m tall, to compare different heights. */
data class BodyComposition(
    val bodyFatPercent: Double,
    val source: BodyFatSource,
    val leanMassKg: Double,
    val fatMassKg: Double,
    val ffmi: Double,
    val normalizedFfmi: Double,
) {
    /** Outside this range formulas based on lean mass drift too much to replace the ones based on body weight. */
    val isReliable: Boolean
        get() = bodyFatPercent in RELIABLE_RANGE

    companion object {
        private val RELIABLE_RANGE = 4.0..50.0
        private val STRENGTH_SCALE_RANGE = 0.8..1.1

        /** Null while there is neither a measured value nor enough measurements. */
        fun of(profile: UserProfile): BodyComposition? {
            val measured = profile.bodyFatPercent
            val percent = measured
                ?: profile.measurements?.let { BodyFatEstimator.navy(profile.sex, profile.heightCm, it) }
                ?: return null
            val lean = profile.weightKg * (1 - percent / 100)
            val height = profile.heightCm / 100
            val ffmi = lean / height.pow(2)
            return BodyComposition(
                bodyFatPercent = percent,
                source = if (measured != null) BodyFatSource.MEASURED else BodyFatSource.NAVY,
                leanMassKg = lean,
                fatMassKg = profile.weightKg - lean,
                ffmi = ffmi,
                normalizedFfmi = ffmi + 6.1 * (1.8 - height),
            )
        }

        /** What someone with this lean mass would weigh with an ordinary body fat. Own choice of 18 % and 27 %. */
        fun referenceWeightKg(profile: UserProfile): Double? =
            of(profile)?.takeIf { it.isReliable }?.let { it.leanMassKg / (1 - ordinaryBodyFat(profile.sex)) }

        /** Rule R097: body weight to compare strength with, as a multiple of the real one. 1 when lean mass is unknown. */
        fun strengthScale(profile: UserProfile): Double {
            val lean = of(profile)?.leanMassKg ?: return 1.0
            return (lean / (1 - ordinaryBodyFat(profile.sex)) / profile.weightKg).coerceIn(STRENGTH_SCALE_RANGE)
        }

        private fun ordinaryBodyFat(sex: BiologicalSex): Double = when (sex) {
            BiologicalSex.MALE -> 0.18
            BiologicalSex.FEMALE -> 0.27
        }
    }
}
