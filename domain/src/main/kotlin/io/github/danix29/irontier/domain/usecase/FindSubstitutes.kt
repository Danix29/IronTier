package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.RoutineCoach
import io.github.danix29.irontier.domain.routine.RoutineExercise

/** What to do in the middle of a session when the station of an exercise is taken. */
class FindSubstitutes(private val contexts: LoadCoachContext, private val coach: RoutineCoach = RoutineCoach()) {
    /** @param plan the whole session, to avoid repeating exercises. Empty without a profile or an equivalent. */
    suspend operator fun invoke(planned: RoutineExercise, plan: List<RoutineExercise>): List<CoachItem> {
        val context = contexts() ?: return emptyList()
        val exercise = context.catalog[planned.exerciseId] ?: return emptyList()
        return coach.substitutes(RoutineCoach.itemOf(planned, exercise), plan.mapTo(mutableSetOf()) { it.exerciseId }, context)
    }
}

/**
 * The plan with the exercise at [position] changed for [other]. If some sets were already done, they stay and only the
 * rest changes.
 */
fun List<RoutineExercise>.substitute(position: Int, done: Int, other: RoutineExercise): List<RoutineExercise> {
    val original = this[position]
    val pending = original.sets - done
    if (pending <= 0) return this
    return flatMapIndexed { index, planned ->
        when {
            index != position -> listOf(planned)
            done == 0 -> listOf(other)
            else -> listOf(original.copy(sets = done), other.copy(sets = pending))
        }
    }
}
