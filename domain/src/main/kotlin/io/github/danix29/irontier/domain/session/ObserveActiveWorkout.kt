package io.github.danix29.irontier.domain.session

import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.PlannedExercise
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.ProgressionSuggestion
import io.github.danix29.irontier.domain.routine.RampSet
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.WarmUpPlanner
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class SetDraft(val weightKg: Double, val amount: Int, val rir: Int)

/**
 * @property position index inside [WorkoutSession.exercises].
 * @property previous sets of the last session that included the exercise.
 */
data class SessionExercise(
    val position: Int,
    val exercise: Exercise,
    val plan: RoutineExercise,
    val done: List<PerformedSet>,
    val previous: List<PerformedSet>,
    val suggestion: ProgressionSuggestion,
    val rampSets: List<RampSet>,
) {
    val isComplete: Boolean
        get() = done.size >= plan.sets

    /** Starting values for the next set, so the usual case is a single tap. */
    fun nextSet(): SetDraft = SetDraft(
        weightKg = done.lastOrNull()?.weightKg ?: suggestion.weightKg ?: lightestLoadKg(),
        amount = suggestion.targetAmount,
        rir = plan.target.rir,
    )

    private fun lightestLoadKg(): Double = if (exercise.equipment == Equipment.BARBELL) EMPTY_BAR_KG else 1.0

    private companion object {
        const val EMPTY_BAR_KG = 20.0
    }
}

data class ActiveWorkout(val session: WorkoutSession, val bodyWeightKg: Double, val exercises: List<SessionExercise>)

/** Emits null without a session in progress. */
class ObserveActiveWorkout(
    private val profiles: ProfileRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val progression: ProgressionEngine,
    private val warmUpPlanner: WarmUpPlanner,
    private val clock: Clock,
) {
    operator fun invoke(): Flow<ActiveWorkout?> = combine(
        workouts.activeSession,
        profiles.profile,
        exercises.exercises,
        workouts.setsSince(clock.instant() - TierCalculator.STRENGTH_WINDOW),
    ) { session, profile, catalog, sets ->
        if (session == null || profile == null) return@combine null
        val (today, history) = sets.partition { it.sessionId == session.id }
        ActiveWorkout(session, profile.weightKg, exercisesOf(session, catalog.associateBy { it.id }, today, history))
    }

    private fun exercisesOf(
        session: WorkoutSession,
        catalog: Map<String, Exercise>,
        today: List<PerformedSet>,
        history: List<PerformedSet>,
    ): List<SessionExercise> {
        val done = distribute(session.exercises, today)
        // Exercises deleted from the catalog are skipped but keep their position.
        val planned = session.exercises.mapIndexedNotNull { position, plan ->
            catalog[plan.exerciseId]?.let { position to plannedOf(it, plan, history) }
        }
        val ramps = warmUpPlanner.plan(planned.map { it.second }, drills = emptyList()).rampSets.groupBy { it.exerciseId }
        val firstPositions = planned.distinctBy { it.second.exercise.id }.mapTo(mutableSetOf()) { it.first }
        return planned.map { (position, exercise) ->
            val id = exercise.exercise.id
            SessionExercise(
                position = position,
                exercise = exercise.exercise,
                plan = session.exercises[position],
                done = done[position],
                previous = history.filter { it.exerciseId == id }.groupBy { it.sessionId }.values
                    .maxByOrNull { sets -> sets.maxOf { it.completedAt } }.orEmpty(),
                suggestion = exercise.suggestion,
                rampSets = if (position in firstPositions) ramps[id].orEmpty() else emptyList(),
            )
        }
    }

    private fun plannedOf(exercise: Exercise, plan: RoutineExercise, history: List<PerformedSet>) = PlannedExercise(
        exercise = exercise,
        sets = plan.sets,
        target = plan.target,
        restSeconds = plan.restSeconds,
        suggestion = progression.suggest(exercise, plan.target, history, clock.instant()),
    )

    /** Gives today's sets to the blocks of each exercise in order; the last block keeps any extra ones. */
    private fun distribute(plan: List<RoutineExercise>, today: List<PerformedSet>): List<List<PerformedSet>> {
        val pending = today.groupBy { it.exerciseId }.toMutableMap()
        return plan.mapIndexed { index, block ->
            val available = pending[block.exerciseId].orEmpty()
            val isLast = plan.drop(index + 1).none { it.exerciseId == block.exerciseId }
            val own = if (isLast) available else available.take(block.sets)
            pending[block.exerciseId] = available.drop(own.size)
            own
        }
    }
}
