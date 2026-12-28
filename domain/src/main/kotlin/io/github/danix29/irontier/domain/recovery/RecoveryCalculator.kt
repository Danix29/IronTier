package io.github.danix29.irontier.domain.recovery

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import java.time.Duration
import java.time.Instant

enum class RecoveryStatus { FATIGUED, RECOVERING, RECOVERED }

/** @property fatigue 0 (fresh) to 1 (maximum). */
data class MuscleRecovery(
    val fatigue: Double,
    val status: RecoveryStatus,
    val lastStimulusAt: Instant?,
    val hoursUntilRecovered: Double,
)

/**
 * Each session adds fatigue proportional to its dose, which fades linearly over 48 h (light) to 72 h (maximal).
 *
 * The window depends on dose and proximity to failure, which studies link to slower recovery
 * (https://pubmed.ncbi.nlm.nih.gov/28965198/, https://pmc.ncbi.nlm.nih.gov/articles/PMC9908800).
 * It does not depend on muscle size, for which no direct evidence was found.
 * The linear shape and the constants are an own simplification.
 */
class RecoveryCalculator {
    fun evaluate(
        sets: List<PerformedSet>,
        exercises: Map<String, Exercise>,
        now: Instant,
    ): Map<MuscleGroup, MuscleRecovery> {
        val known = sets.mapNotNull { set -> exercises[set.exerciseId]?.let { set to it } }
        return MuscleGroup.entries.associateWith { muscle -> recoveryOf(muscle, known, now) }
    }

    private fun recoveryOf(
        muscle: MuscleGroup,
        sets: List<Pair<PerformedSet, Exercise>>,
        now: Instant,
    ): MuscleRecovery {
        val bouts = sets
            .filter { (_, exercise) -> muscle in exercise.stimulus }
            .groupBy { (set, _) -> set.sessionId }
            .values
            .map { session -> boutOf(muscle, session, now) }

        val fatigue = bouts.sumOf { it.dose * (it.hoursLeft / it.windowHours) }.coerceAtMost(1.0)
        val status = when {
            fatigue >= FATIGUED_THRESHOLD -> RecoveryStatus.FATIGUED
            fatigue > 0.0 -> RecoveryStatus.RECOVERING
            else -> RecoveryStatus.RECOVERED
        }
        return MuscleRecovery(
            fatigue = fatigue,
            status = status,
            lastStimulusAt = bouts.maxOfOrNull { it.endedAt },
            hoursUntilRecovered = bouts.maxOfOrNull { it.hoursLeft } ?: 0.0,
        )
    }

    private fun boutOf(muscle: MuscleGroup, session: List<Pair<PerformedSet, Exercise>>, now: Instant): Bout {
        val hardSets = session.sumOf { (set, exercise) -> exercise.stimulus.getValue(muscle) * effort(set.rir) }
        val dose = (hardSets / MAXIMAL_SESSION_SETS).coerceAtMost(1.0)
        val window = MIN_WINDOW_HOURS + (MAX_WINDOW_HOURS - MIN_WINDOW_HOURS) * dose
        val endedAt = session.maxOf { (set, _) -> set.completedAt }
        val elapsedHours = (Duration.between(endedAt, now).toMillis() / MILLIS_PER_HOUR).coerceAtLeast(0.0)
        return Bout(dose, window, (window - elapsedHours).coerceAtLeast(0.0), endedAt)
    }

    private fun effort(rir: Int): Double = (1.0 - rir * EFFORT_LOSS_PER_RIR).coerceAtLeast(MIN_EFFORT)

    private data class Bout(val dose: Double, val windowHours: Double, val hoursLeft: Double, val endedAt: Instant)

    private companion object {
        const val MIN_WINDOW_HOURS = 48.0
        const val MAX_WINDOW_HOURS = 72.0
        const val MAXIMAL_SESSION_SETS = 6.0
        const val FATIGUED_THRESHOLD = 0.5
        const val EFFORT_LOSS_PER_RIR = 0.1
        const val MIN_EFFORT = 0.3
        const val MILLIS_PER_HOUR = 3_600_000.0
    }
}
