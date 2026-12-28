package io.github.danix29.irontier.domain.session

import io.github.danix29.irontier.domain.coach.Autoregulator
import io.github.danix29.irontier.domain.coach.BiometricAdapter
import io.github.danix29.irontier.domain.coach.Breathing
import io.github.danix29.irontier.domain.coach.LoadMath
import io.github.danix29.irontier.domain.coach.NextSet
import io.github.danix29.irontier.domain.coach.WarmUpDesigner
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.PlannedExercise
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.ProgressionSuggestion
import io.github.danix29.irontier.domain.routine.RampSet
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

data class SetDraft(val weightKg: Double, val amount: Int, val rir: Int)

/**
 * @property position index inside [WorkoutSession.exercises].
 * @property backOffKg load after the first set, when it is lower.
 * @property breathing how to breathe with this load, R099.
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
    val loads: GymLoads = GymLoads(),
    val backOffKg: Double? = null,
    val breathing: Breathing = Breathing.EXHALE_ON_EFFORT,
) {
    val isComplete: Boolean
        get() = done.size >= plan.sets

    /** What the last set changes. */
    private val upNext: NextSet
        get() {
            val draft = SetDraft(
                weightKg = done.lastOrNull()?.weightKg ?: suggestion.weightKg ?: lightestLoadKg(),
                amount = suggestion.targetAmount,
                rir = plan.target.rir,
            )
            val next = Autoregulator.nextSet(draft, exercise, done, plan.target.rir, loads)
            if (done.size != 1 || backOffKg == null) return next
            return next.copy(draft = next.draft.copy(weightKg = minOf(backOffKg, next.draft.weightKg)))
        }

    /** Rest after the last set. */
    val restSeconds: Int
        get() = plan.restSeconds + upNext.extraRestSeconds

    /** Starting values for the next set, so the usual case is a single tap. */
    fun nextSet(): SetDraft = upNext.draft

    /** The next and the previous load of this gym, for the buttons of the weight. R051. */
    fun heavierThan(kg: Double): Double = LoadMath.nextUp(kg, exercise, loads) ?: kg

    fun lighterThan(kg: Double): Double = LoadMath.nextDown(kg, exercise, loads)

    private fun lightestLoadKg(): Double =
        if (exercise.loadType == LoadType.EXTERNAL) LoadMath.roundDown(0.0, exercise, loads) else 0.0
}

data class ActiveWorkout(val session: WorkoutSession, val bodyWeightKg: Double, val exercises: List<SessionExercise>) {
    /** R070: static stretches, once everything is done. */
    val coolDown: List<String> get() = WarmUpDesigner.coolDown(exercises.filter { it.done.isNotEmpty() }.map { it.exercise })

    /** Position of the exercise after one more set of [current]: R043, the two of a superset take turns. Null follows the plan. */
    fun afterSetOf(current: SessionExercise): Int? {
        val partner = current.plan.superset?.let { group ->
            exercises.firstOrNull { it.position != current.position && it.plan.superset == group }
        }
        return when {
            partner != null && !partner.isComplete -> partner.position
            current.done.size + 1 < current.plan.sets -> current.position
            else -> null
        }
    }
}

/** Emits null without a session in progress. */
class ObserveActiveWorkout(
    private val profiles: ProfileRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val gyms: GymProfileRepository,
    private val progression: ProgressionEngine,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** It goes through months of sets after each one done, too much for the thread that draws the screen. */
    operator fun invoke(): Flow<ActiveWorkout?> = combine(
        workouts.activeSession,
        profiles.profile,
        exercises.exercises,
        workouts.setsSince(clock.instant() - TierCalculator.STRENGTH_WINDOW),
        gyms.activeGym,
    ) { session, profile, catalog, sets, gym ->
        if (session == null || profile == null) return@combine null
        val (today, history) = sets.partition { it.sessionId == session.id }
        ActiveWorkout(session, profile.weightKg, exercisesOf(session, catalog.associateBy { it.id }, today, history, gym.loads, profile))
    }.flowOn(dispatcher)

    private fun exercisesOf(
        session: WorkoutSession,
        catalog: Map<String, Exercise>,
        today: List<PerformedSet>,
        history: List<PerformedSet>,
        loads: GymLoads,
        profile: UserProfile,
    ): List<SessionExercise> {
        val age = profile.ageOn(clock.instant().atZone(ZoneOffset.UTC).toLocalDate())
        val done = distribute(session.exercises, today)
        // Exercises deleted from the catalog are skipped but keep their position.
        val planned = session.exercises.mapIndexedNotNull { position, plan ->
            catalog[plan.exerciseId]?.let { position to plannedOf(it, plan, history) }
        }
        val ramps = WarmUpDesigner.ramps(planned.map { (_, item) -> item.exercise to item.suggestion.weightKg }, loads).groupBy { it.exerciseId }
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
                loads = loads,
                backOffKg = exercise.suggestion.weightKg?.let { LoadMath.backOffKg(it, exercise.exercise, exercise.sets, profile.goal, loads) },
                breathing = BiometricAdapter.breathing(exercise.exercise, exercise.target, age),
            )
        }
    }

    private fun plannedOf(exercise: Exercise, plan: RoutineExercise, history: List<PerformedSet>) = PlannedExercise(
        exercise = exercise,
        sets = plan.sets,
        target = plan.target,
        restSeconds = plan.restSeconds,
        suggestion = progression.suggest(exercise, plan.target, history, clock.instant()).let { suggestion ->
            // The coach already decided the weight with much more information.
            if (plan.weightKg == null) suggestion else suggestion.copy(weightKg = plan.weightKg, targetAmount = suggestion.targetAmount.coerceIn(plan.target.range))
        },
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
