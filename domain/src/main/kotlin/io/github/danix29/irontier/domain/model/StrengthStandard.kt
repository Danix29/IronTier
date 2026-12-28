package io.github.danix29.irontier.domain.model

/**
 * One-repetition maximum, as a multiple of body weight, that marks the MASTER tier.
 *
 * Source: 90th percentile of drug-tested, unequipped lifters aged 18-35 in van den Hoek et al. (2024),
 * "Normative data for the squat, bench press and deadlift exercises in powerlifting",
 * https://pubmed.ncbi.nlm.nih.gov/39060209/
 */
enum class MainLift(private val masterMale: Double, private val masterFemale: Double) {
    BENCH_PRESS(masterMale = 1.95, masterFemale = 1.35),
    SQUAT(masterMale = 2.83, masterFemale = 2.26),
    DEADLIFT(masterMale = 3.25, masterFemale = 2.66),
    ;

    fun masterRatio(sex: BiologicalSex): Double = when (sex) {
        BiologicalSex.MALE -> masterMale
        BiologicalSex.FEMALE -> masterFemale
    }
}

/** Performance that earns the MASTER tier in an exercise. Every other tier is a fraction of it. */
sealed interface StrengthStandard {
    /**
     * Load relative to body weight. A [proportion] other than 1.0 is an OWN ESTIMATE of how the exercise
     * compares with its [anchor] lift, not a published norm.
     */
    data class RelativeLoad(val anchor: MainLift, val proportion: Double = 1.0) : StrengthStandard {
        init {
            require(proportion > 0.0 && proportion.isFinite()) { "proportion must be positive, was $proportion" }
        }
    }

    /** Unloaded repetitions to failure. */
    data class Repetitions(val masterMale: Int, val masterFemale: Int) : StrengthStandard {
        init {
            require(masterMale > 0 && masterFemale > 0) { "master repetitions must be positive" }
        }

        fun master(sex: BiologicalSex): Int = when (sex) {
            BiologicalSex.MALE -> masterMale
            BiologicalSex.FEMALE -> masterFemale
        }
    }

    /** Isometric hold. */
    data class HoldTime(val masterSeconds: Int) : StrengthStandard {
        init {
            require(masterSeconds > 0) { "masterSeconds must be positive, was $masterSeconds" }
        }
    }
}
