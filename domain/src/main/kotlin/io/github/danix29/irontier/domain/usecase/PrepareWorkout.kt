package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.coach.CoachContext
import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.CoachedDay
import io.github.danix29.irontier.domain.coach.RoutineCoach
import io.github.danix29.irontier.domain.coach.TodayState
import io.github.danix29.irontier.domain.gym.CrowdModel
import io.github.danix29.irontier.domain.gym.TimeAdvice
import io.github.danix29.irontier.domain.gym.TrainingTimeAdvisor
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.routine.DayFocus
import kotlinx.coroutines.flow.first

sealed interface WorkoutSource {
    /** @property index position in the generated week. */
    data class PlanDay(val index: Int) : WorkoutSource

    data class Saved(val routineId: Long) : WorkoutSource
}

/**
 * A session ready to be shown, changed and started.
 *
 * @property title name given by the user; null for a day of the plan, which has a [focus] instead.
 */
class PreparedWorkout(
    val title: String?,
    val focus: DayFocus?,
    val context: CoachContext,
    val day: CoachedDay,
    private val coach: RoutineCoach,
) {
    /** Whether this is a good moment for these exercises. */
    val timing: TimeAdvice by lazy {
        TrainingTimeAdvisor().advise(
            sets = day.items.map { it.exercise to it.sets },
            gym = context.gym,
            crowd = CrowdModel(context.gym, context.reports, context.now, context.sharedOccupancy),
            day = context.dayOfWeek,
            hour = context.hour,
            minutes = day.time.totalMinutes,
        )
    }

    /** Equivalents for an exercise whose station is busy. */
    fun substitutes(position: Int): List<CoachItem> =
        coach.substitutes(day.items[position], day.items.mapTo(mutableSetOf()) { it.exercise.id }, context)

    fun swap(position: Int, other: CoachItem): PreparedWorkout {
        val items = day.items.toMutableList().also { it[position] = other }
        return PreparedWorkout(title, focus, context, coach.refresh(items, context, day.advice), coach)
    }
}

/** Details a day of the plan or a saved routine for this moment. Returns null if it no longer exists. */
class PrepareWorkout(
    private val contexts: LoadCoachContext,
    private val generatePlan: GenerateWeeklyPlan,
    private val routines: RoutineRepository,
    private val settings: SettingsRepository,
    private val coach: RoutineCoach = RoutineCoach(),
) {
    suspend operator fun invoke(source: WorkoutSource, today: TodayState = TodayState()): PreparedWorkout? = when (source) {
        is WorkoutSource.PlanDay -> planDay(source.index, today)
        is WorkoutSource.Saved -> saved(source.routineId, today)
    }

    private suspend fun planDay(index: Int, today: TodayState): PreparedWorkout? {
        val days = generatePlan(settings.settings.first().equipment)?.days ?: return null
        val day = days.getOrNull(index) ?: return null
        val context = contexts(today, occurrence = days.take(index).count { it.focus == day.focus }) ?: return null
        val items = day.exercises.map { CoachItem(it.exercise, it.sets, it.target, it.restSeconds) }
        return PreparedWorkout(title = null, day.focus, context, coach.coach(items, context), coach)
    }

    private suspend fun saved(id: Long, today: TodayState): PreparedWorkout? {
        val routine = routines.routines.first().firstOrNull { it.id == id } ?: return null
        val context = contexts(today) ?: return null
        val items = routine.exercises.mapNotNull { planned ->
            context.catalog[planned.exerciseId]?.let { RoutineCoach.itemOf(planned, it) }
        }
        return PreparedWorkout(routine.name, focus = null, context, coach.detailOnly(items, context), coach)
    }
}
