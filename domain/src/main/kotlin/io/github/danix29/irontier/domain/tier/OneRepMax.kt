package io.github.danix29.irontier.domain.tier

/** One-repetition maximum estimated with the Epley formula. */
object OneRepMax {
    /** Rep-max formulas lose accuracy beyond about 12 repetitions, so extra ones are not credited. */
    private const val MAX_RELIABLE_REPS = 12

    fun epley(loadKg: Double, reps: Int, rir: Int = 0): Double {
        require(loadKg >= 0.0 && loadKg.isFinite()) { "loadKg must be a non-negative number, was $loadKg" }
        require(reps > 0) { "reps must be positive, was $reps" }
        require(rir >= 0) { "rir must not be negative, was $rir" }

        val repsToFailure = (reps + rir).coerceAtMost(MAX_RELIABLE_REPS)
        return if (repsToFailure == 1) loadKg else loadKg * (1 + repsToFailure / 30.0)
    }
}
