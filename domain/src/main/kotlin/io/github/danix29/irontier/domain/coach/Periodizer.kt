package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.TrainingGoal
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil

/**
 * Where today falls in the training block.
 *
 * @property week from 1 to [length]; the last one is the deload.
 * @property block how many blocks were finished before, without a long break.
 * @property isReturn first week after a long break.
 */
data class BlockPhase(val week: Int, val length: Int, val block: Int, val isReturn: Boolean) {
    val isDeload: Boolean get() = week == length
    val isLastLoad: Boolean get() = week == length - 1
}

/** Blocks, waves and deloads. Rules R001-R010. */
object Periodizer {
    private val LONG_BREAK: Duration = Duration.ofDays(14)
    private const val DAYS_PER_WEEK = 7
    private const val REDUCED_SETS = 0.6
    private const val DELOAD_WEIGHT = 0.9
    private const val WAVE_REPS = 3
    private const val MAX_SETS = 5
    private const val HEAVY_REPS = 6
    private val HEAVY_RECOVERY: Duration = Duration.ofHours(48)

    fun phase(context: CoachContext): BlockPhase {
        // R001: more advanced lifters load more, so they need to stop sooner.
        val length = when (context.profile.experience) {
            ExperienceLevel.BEGINNER -> 6
            ExperienceLevel.INTERMEDIATE -> 5
            ExperienceLevel.ADVANCED -> 4
        }
        val dates = context.trainingDates
        val start = blockStart(dates, context.now)
        val weeks = (Duration.between(start, context.now).toDays() / DAYS_PER_WEEK).toInt()
        // R008: only a return if there was training before the break.
        val isReturn = weeks == 0 && dates.isNotEmpty() && dates.first() < start
        val week = if (Autoregulator.needsDeload(context)) length else weeks % length + 1
        return BlockPhase(week, length, weeks / length, isReturn)
    }

    /** First training day after the last long break; now when the break is still going on. */
    private fun blockStart(dates: List<Instant>, now: Instant): Instant {
        var start = now
        for (date in dates.asReversed()) {
            if (Duration.between(date, start) > LONG_BREAK) break
            start = date
        }
        return start
    }

    fun apply(items: List<CoachItem>, phase: BlockPhase, context: CoachContext): List<CoachItem> {
        val firstCompound = items.firstOrNull { it.exercise.mechanic == Mechanic.COMPOUND }
        return items.map { item ->
            item.withEffort(phase).withVolume(phase, isFirst = item === firstCompound).withRange(phase, context)
        }
    }

    /** R002 and R004. */
    private fun CoachItem.withEffort(phase: BlockPhase): CoachItem {
        val floor = if (exercise.mechanic == Mechanic.COMPOUND) 1 else 0
        return when {
            phase.isDeload -> withRir(target.rir + 2).copy(loadFactor = loadFactor * DELOAD_WEIGHT)
                .note("R004", "Semana de descarga: menos series, menos peso y lejos del fallo.")
            phase.week == 1 -> withRir(target.rir + 1)
            phase.isLastLoad -> withRir(maxOf(target.rir - 1, floor))
            else -> this
        }
    }

    /** R003, R006 and R008. */
    private fun CoachItem.withVolume(phase: BlockPhase, isFirst: Boolean): CoachItem = when {
        phase.isDeload || phase.isReturn -> withSets(ceil(sets * REDUCED_SETS).toInt())
        isFirst -> withSets(maxOf(sets, minOf(sets + (phase.week - 1) / 2, MAX_SETS)))
        else -> this
    }

    private fun CoachItem.withRange(phase: BlockPhase, context: CoachContext): CoachItem {
        val isCompound = exercise.mechanic == Mechanic.COMPOUND
        val waves = context.occurrence % 2 == 1 && context.profile.experience != ExperienceLevel.BEGINNER // R005 and R007
        return when {
            wasHeavyRecently(context) -> shift(WAVE_REPS).note("R010", "Este movimiento fue pesado hace menos de 48 h: hoy, más repeticiones y menos peso.")
            waves -> shift(WAVE_REPS)
            phase.isLastLoad && isCompound && context.profile.goal == TrainingGoal.STRENGTH -> shift(-1) // R009
            else -> this
        }
    }

    private fun CoachItem.shift(reps: Int): CoachItem {
        val range = (target.range.first + reps).coerceAtLeast(1)..(target.range.last + reps).coerceAtLeast(1)
        return copy(target = target.copy(range = range), isShifted = true)
    }

    /** R010. */
    private fun CoachItem.wasHeavyRecently(context: CoachContext): Boolean = context.history.any { set ->
        set.weightKg > 0 && set.reps in 1..HEAVY_REPS &&
            Duration.between(set.completedAt, context.now) < HEAVY_RECOVERY &&
            context.catalog[set.exerciseId]?.let { ExerciseTraits.of(it).pattern } == traits.pattern
    }
}
