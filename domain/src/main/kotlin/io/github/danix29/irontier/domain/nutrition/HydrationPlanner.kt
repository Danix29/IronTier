package io.github.danix29.irontier.domain.nutrition

import io.github.danix29.irontier.domain.model.PerformedSet
import java.time.Duration
import kotlin.math.roundToInt

/** @property intensity 0 is easy and 1 is every set to failure. */
data class TrainingLoad(val minutes: Int, val intensity: Double) {
    init {
        require(minutes >= 0) { "minutes must not be negative, was $minutes" }
        require(intensity in 0.0..1.0) { "intensity must be in 0..1, was $intensity" }
    }

    companion object {
        private const val EASY_RIR = 4.0
        private const val MINUTES_BEFORE_FIRST_SET = 3

        /** A set logged hours later belongs to a session that was left open, not to a longer one. */
        private const val MAX_SESSION_MINUTES = 180
        val NONE = TrainingLoad(0, 0.0)

        /** From the sets done during the day. */
        fun of(sets: List<PerformedSet>): TrainingLoad {
            if (sets.isEmpty()) return NONE
            val minutes = sets.groupBy { it.sessionId }.values.sumOf { session ->
                val length = Duration.between(session.minOf { it.completedAt }, session.maxOf { it.completedAt }).toMinutes()
                (length + MINUTES_BEFORE_FIRST_SET).coerceAtMost(MAX_SESSION_MINUTES.toLong()).toInt()
            }
            return TrainingLoad(minutes, (1 - sets.map { it.rir }.average() / EASY_RIR).coerceIn(0.0, 1.0))
        }
    }
}

data class HydrationGoal(val baseMl: Int, val trainingMl: Int, val adjustmentMl: Int, val totalMl: Int)

/** Drinks of the day, water included. General guidance for healthy adults, not medical advice. */
object HydrationPlanner {
    val RANGE_ML = 1500..6000
    val ADJUSTMENT_RANGE_ML = -2000..2000
    val QUICK_ML = listOf(250, 500, 750)
    private const val ML_PER_KG = 35
    private const val ML_PER_KG_OLDER = 30
    private const val OLDER_AGE = 55
    private const val EASY_ML_PER_HOUR = 300
    private const val HARD_ML_PER_HOUR = 600
    private const val STEP_ML = 50
    private const val MINUTES_PER_DAY = 24 * 60

    fun goal(weightKg: Double, age: Int, training: TrainingLoad, adjustmentMl: Int = 0): HydrationGoal {
        require(weightKg.isFinite() && weightKg > 0) { "weightKg must be positive, was $weightKg" }
        val adjustment = adjustmentMl.coerceIn(ADJUSTMENT_RANGE_ML)
        val base = roundToStep(weightKg * if (age > OLDER_AGE) ML_PER_KG_OLDER else ML_PER_KG)
        val perHour = EASY_ML_PER_HOUR + (HARD_ML_PER_HOUR - EASY_ML_PER_HOUR) * training.intensity
        val extra = roundToStep(perHour * training.minutes.coerceAtMost(MINUTES_PER_DAY) / 60)
        return HydrationGoal(base, extra, adjustment, roundToStep((base + extra + adjustment).toDouble()).coerceIn(RANGE_ML))
    }

    private fun roundToStep(ml: Double): Int = (ml / STEP_ML).roundToInt() * STEP_ML
}
