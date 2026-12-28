package io.github.danix29.irontier.presentation.session

import androidx.compose.foundation.layout.size
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.session.ActiveWorkout
import io.github.danix29.irontier.domain.session.ObserveActiveWorkout
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.session.RestTimer
import io.github.danix29.irontier.domain.session.SessionExercise
import io.github.danix29.irontier.domain.session.SetDraft
import io.github.danix29.irontier.presentation.components.Loading
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

sealed interface SessionState {
    data object Loading : SessionState

    /** There is no session in progress: it was finished or discarded. */
    data object Ended : SessionState

    /** @property current null when the session has no exercises yet. */
    data class Active(val workout: ActiveWorkout, val current: SessionExercise?, val draft: SetDraft?) : SessionState {
        val totalSets: Int get() = workout.exercises.sumOf { it.done.size }
        val isComplete: Boolean get() = workout.exercises.isNotEmpty() && workout.exercises.all { it.isComplete }
    }
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    observeActiveWorkout: ObserveActiveWorkout,
    private val workouts: WorkoutRepository,
    private val profiles: ProfileRepository,
    private val restTimer: RestTimer,
    private val clock: Clock,
) : ViewModel() {
    /** Exercise picked by hand; null follows the plan. */
    private val chosen = MutableStateFlow<Int?>(null)
    private val edited = MutableStateFlow<SetDraft?>(null)
    private val saving = Mutex()

    val state: StateFlow<SessionState> =
        combine(flow { emitAll(observeActiveWorkout()) }, chosen, edited) { workout, position, draft ->
            if (workout == null) return@combine SessionState.Ended
            val current = workout.exercises.firstOrNull { it.position == position }
                ?: workout.exercises.firstOrNull { !it.isComplete }
                ?: workout.exercises.lastOrNull()
            SessionState.Active(workout, current, draft ?: current?.nextSet())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Loading)

    val rest: StateFlow<RestPeriod?> = restTimer.rest.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun now(): Instant = clock.instant()

    fun choose(position: Int) {
        chosen.value = position
        edited.value = null
    }

    fun edit(draft: SetDraft) {
        edited.value = draft
    }

    fun logSet() = exclusively { active ->
        val current = active.current ?: return@exclusively
        val draft = active.draft ?: return@exclusively
        val isTimed = current.exercise.loadType == LoadType.DURATION
        workouts.add(
            listOf(
                PerformedSet(
                    sessionId = active.workout.session.id,
                    exerciseId = current.exercise.id,
                    completedAt = clock.instant(),
                    bodyWeightKg = active.workout.bodyWeightKg,
                    rir = draft.rir,
                    weightKg = draft.weightKg,
                    reps = if (isTimed) 0 else draft.amount,
                    durationSeconds = if (isTimed) draft.amount else 0,
                ),
            ),
        )
        edited.value = null
        if (current.done.size + 1 >= current.plan.sets) chosen.value = null
        val pending = active.workout.exercises.sumOf { (it.plan.sets - it.done.size).coerceAtLeast(0) }
        val wasExtra = current.isComplete
        if (pending > (if (wasExtra) 0 else 1)) restTimer.start(Duration.ofSeconds(current.plan.restSeconds.toLong()))
    }

    /** Removes the last set of the exercise on screen. */
    fun undo() = exclusively { active ->
        val current = active.current ?: return@exclusively
        chosen.value = current.position
        workouts.deleteLastSet(active.workout.session.id, current.exercise.id)
        restTimer.stop()
    }

    fun extendRest(seconds: Long) {
        viewModelScope.launch { restTimer.extend(Duration.ofSeconds(seconds)) }
    }

    fun skipRest() {
        viewModelScope.launch { restTimer.stop() }
    }

    fun addExercise(exercise: Exercise) = exclusively { active ->
        val profile = profiles.profile.first() ?: return@exclusively
        val session = active.workout.session
        workouts.updateExercises(session.id, session.exercises + SetPrescription.defaultFor(exercise, profile))
        choose(session.exercises.size)
    }

    fun changeSets(exercise: SessionExercise, sets: Int) = exclusively { active ->
        if (sets !in RoutineExercise.SETS_RANGE) return@exclusively
        val session = active.workout.session
        val changed = session.exercises.toMutableList().also { it[exercise.position] = exercise.plan.copy(sets = sets) }
        workouts.updateExercises(session.id, changed)
    }

    /** Only before its first set: afterwards the work done has to stay visible. */
    fun removeExercise(exercise: SessionExercise) = exclusively { active ->
        if (exercise.done.isNotEmpty()) return@exclusively
        val session = active.workout.session
        workouts.updateExercises(session.id, session.exercises.filterIndexed { index, _ -> index != exercise.position })
        chosen.value = null
        edited.value = null
    }

    /** An empty session is not worth keeping. */
    fun finish() = exclusively { active ->
        restTimer.stop()
        val id = active.workout.session.id
        if (active.totalSets == 0) workouts.discardSession(id) else workouts.finishSession(id, clock.instant())
    }

    fun discard() = exclusively { active ->
        restTimer.stop()
        workouts.discardSession(active.workout.session.id)
    }

    /** Ignores taps that arrive while the previous one is still being saved. */
    private fun exclusively(action: suspend (SessionState.Active) -> Unit) {
        val active = state.value as? SessionState.Active ?: return
        if (!saving.tryLock()) return
        viewModelScope.launch {
            try {
                action(active)
            } finally {
                saving.unlock()
            }
        }
    }
}
