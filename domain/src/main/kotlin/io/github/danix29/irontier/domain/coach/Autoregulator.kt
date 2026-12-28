package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.routine.VolumePlanner
import io.github.danix29.irontier.domain.session.SetDraft
import java.time.Duration

/** @property extraRestSeconds rest to add before the next set. */
data class NextSet(val draft: SetDraft, val extraRestSeconds: Int)

/** Adapts the plan to how the user really is. Rules R011-R020. */
object Autoregulator {
    private const val BAD_DAY_WEIGHT = 0.95
    private const val STRENGTH_DROP = 0.95
    private const val DECLINING_EXERCISES = 3
    private val RECENT: Duration = Duration.ofDays(10)
    private const val FATIGUED = 0.5
    private const val EXHAUSTED = 0.85
    private const val MIN_SETS = 2
    private const val EFFORT_GAP = 2
    private const val HARDER_WEIGHT = 0.95
    private const val REPS_KEPT = 0.75
    private const val EXTRA_REST_SECONDS = 30
    private const val FAILURE_SESSIONS = 3
    private val REST_OF_WEEK: Duration = Duration.ofDays(6)

    /** R011 and R012. */
    fun applyReadiness(item: CoachItem, readiness: Readiness): CoachItem = when (readiness) {
        Readiness.LOW -> item.withRir(item.target.rir + 1).copy(loadFactor = item.loadFactor * BAD_DAY_WEIGHT)
            .note("R011", "Hoy, un 5 % menos de peso y una repetición más en reserva.")
        Readiness.NORMAL -> item
        Readiness.HIGH ->
            if (item.exercise.mechanic == Mechanic.ISOLATION) item.withRir(maxOf(item.target.rir - 1, 0)) else item
    }

    /** Best estimated maximum of each session, oldest first. Only to compare sessions with each other. */
    fun maxesBySession(exercise: Exercise, context: CoachContext): List<Double> =
        context.sessionsOf(exercise).mapNotNull { session -> session.mapNotNull { LoadMath.effortKg(it, exercise) }.maxOrNull() }

    /** R013: compares the last session with the best of the two before. */
    fun applyTrend(item: CoachItem, context: CoachContext): CoachItem {
        val maxes = maxesBySession(item.exercise, context).takeLast(3)
        val before = maxes.dropLast(1).maxOrNull() ?: return item
        if (maxes.last() > before * STRENGTH_DROP) return item
        return item.withSets(maxOf(item.sets - 1, minOf(item.sets, MIN_SETS)))
            .note("R013", "Tu fuerza bajó en la última sesión: hoy, una serie menos.")
    }

    /** R014: several exercises getting worse at once is tiredness, not a bad day. */
    fun needsDeload(context: CoachContext): Boolean = context.sessions.count { (id, sessions) ->
        val exercise = context.catalog[id] ?: return@count false
        val isRecent = Duration.between(sessions.last().maxOf { it.completedAt }, context.now) < RECENT
        val maxes = maxesBySession(exercise, context).takeLast(3)
        isRecent && maxes.size == 3 && maxes[2] < maxes[1] && maxes[1] < maxes[0] && maxes[2] < maxes[0] * STRENGTH_DROP
    } >= DECLINING_EXERCISES

    /** R015: looks at the most tired of the muscles that do most of the work. */
    fun applyFatigue(item: CoachItem, context: CoachContext): CoachItem {
        val fatigue = item.exercise.primaryMuscles.maxOf { context.recovery[it]?.fatigue ?: 0.0 }
        val sets = when {
            fatigue >= EXHAUSTED -> MIN_SETS
            fatigue >= FATIGUED -> item.sets - 1
            else -> return item
        }
        return item.withSets(sets.coerceAtLeast(MIN_SETS).coerceAtMost(item.sets))
            .note("R015", "El músculo aún se está recuperando: hoy, menos series.")
    }

    /** R016, R017 and R018: what the set just done says about the next one. */
    fun nextSet(draft: SetDraft, exercise: Exercise, done: List<PerformedSet>, targetRir: Int, loads: GymLoads): NextSet {
        val last = done.lastOrNull() ?: return NextSet(draft, 0)
        val gap = last.rir - targetRir
        val weight = when {
            exercise.loadType != LoadType.EXTERNAL || last.weightKg == 0.0 -> draft.weightKg
            gap <= -EFFORT_GAP -> LoadMath.roundDown(last.weightKg * HARDER_WEIGHT, exercise, loads)
            gap >= EFFORT_GAP -> LoadMath.nextUp(last.weightKg, exercise, loads) ?: draft.weightKg
            else -> draft.weightKg
        }
        val first = done.first()
        val isDropping = first.reps > 0 && last.weightKg >= first.weightKg && last.reps < first.reps * REPS_KEPT
        return NextSet(draft.copy(weightKg = weight), if (isDropping) EXTRA_REST_SECONDS else 0)
    }

    /**
     * R019: trims what would take a muscle over the weekly maximum. Helping counts as half a set, like in the plan, but
     * nobody stops pressing because of tired triceps: only the main muscles of an exercise can trim it.
     */
    fun capWeeklyVolume(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val volume = MuscleGroup.entries.associateWithTo(mutableMapOf()) { 0.0 }
        fun add(exercise: Exercise, sets: Int) = exercise.stimulus.forEach { (muscle, share) -> volume[muscle] = volume.getValue(muscle) + share * sets }
        context.history
            .filter { it.isEffective && Duration.between(it.completedAt, context.now) < REST_OF_WEEK }
            .forEach { set -> context.catalog[set.exerciseId]?.let { add(it, 1) } }
        fun trim(item: CoachItem, sets: Int) = item.withSets(sets).note("R019", "Recortado: este músculo ya llega a 20 series esta semana.")
        return items.mapNotNull { item ->
            val room = item.exercise.primaryMuscles.minOf { VolumePlanner.MAX_WEEKLY_SETS - volume.getValue(it) }.toInt()
            val sets = minOf(item.sets, room)
            if (sets < minOf(item.sets, MIN_SETS)) return@mapNotNull null
            add(item.exercise, sets)
            if (sets == item.sets) item else trim(item, sets)
        }.ifEmpty { items.take(1).map { trim(it, minOf(it.sets, MIN_SETS)) } }
    }

    /** R020. */
    fun applyFailureHabit(item: CoachItem, context: CoachContext): CoachItem {
        val sessions = context.sessionsOf(item.exercise).takeLast(FAILURE_SESSIONS)
        val alwaysFails = sessions.size == FAILURE_SESSIONS && sessions.all { session -> session.minOf { it.rir } == 0 }
        if (!alwaysFails || item.exercise.mechanic != Mechanic.COMPOUND) return item
        return item.withRir(item.target.rir + 1).note("R020", "Llevas tres sesiones al fallo: hoy, deja una más en reserva.")
    }
}
