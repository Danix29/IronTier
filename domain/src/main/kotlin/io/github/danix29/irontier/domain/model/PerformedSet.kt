package io.github.danix29.irontier.domain.model

import java.time.Instant

/**
 * A completed set.
 *
 * @property bodyWeightKg snapshot at training time, so later weight changes do not rewrite past performance.
 * @property weightKg total external load. For dumbbells, the sum of both hands.
 * @property rir repetitions in reserve; 0 means failure.
 */
data class PerformedSet(
    val sessionId: Long,
    val exerciseId: String,
    val completedAt: Instant,
    val bodyWeightKg: Double,
    val rir: Int,
    val weightKg: Double = 0.0,
    val reps: Int = 0,
    val durationSeconds: Int = 0,
) {
    init {
        require(bodyWeightKg in UserProfile.WEIGHT_RANGE_KG) { "bodyWeightKg out of range: $bodyWeightKg" }
        require(weightKg in 0.0..MAX_WEIGHT_KG) { "weightKg out of range: $weightKg" }
        require(rir in RIR_RANGE) { "rir must be in $RIR_RANGE, was $rir" }
        require(reps >= 0 && durationSeconds >= 0) { "reps and durationSeconds must not be negative" }
        require(reps > 0 || durationSeconds > 0) { "a set needs repetitions or a duration" }
    }

    /** Close enough to failure to count towards weekly volume. */
    val isEffective: Boolean
        get() = rir <= MAX_EFFECTIVE_RIR

    companion object {
        const val MAX_WEIGHT_KG = 1000.0
        const val MAX_EFFECTIVE_RIR = 4
        val RIR_RANGE = 0..10
    }
}
