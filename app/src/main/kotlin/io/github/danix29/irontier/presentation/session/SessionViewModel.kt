package io.github.danix29.irontier.presentation.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.coach.CoachItem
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
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.GhostDelta
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.GhostSet
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.social.isPersonalRecord
import io.github.danix29.irontier.domain.usecase.FindSubstitutes
import io.github.danix29.irontier.domain.usecase.substitute
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

sealed interface SessionState {
    data object Loading : SessionState

    /** There is no session in progress: it was finished or discarded. */
    data object Ended : SessionState

    /**
     * @property current null when the session has no exercises yet.
     * @property race null without a ghost.
     */
    data class Active(
        val workout: ActiveWorkout,
        val current: SessionExercise?,
        val draft: SetDraft?,
        val race: GhostRace? = null,
    ) : SessionState {
        val totalSets: Int get() = workout.exercises.sumOf { it.done.size }
        val isComplete: Boolean get() = workout.exercises.isNotEmpty() && workout.exercises.all { it.isComplete }
    }
}

/**
 * How the exercise on screen goes against the ghost.
 *
 * @property reference the ghost's version of the next set; null when it did fewer or skipped the exercise.
 * @property next what the next set would win or lose as it is written now.
 * @property done one per set already done; null where the ghost has none.
 */
data class GhostRace(val name: String, val reference: GhostSet?, val next: GhostDelta?, val done: List<GhostDelta?>)

@HiltViewModel
class SessionViewModel @Inject constructor(
    observeActiveWorkout: ObserveActiveWorkout,
    private val workouts: WorkoutRepository,
    private val profiles: ProfileRepository,
    private val restTimer: RestTimer,
    private val ghosts: GhostRepository,
    private val rooms: LiveRooms,
    private val circle: CircleRepository,
    private val clock: Clock,
    private val findSubstitutes: FindSubstitutes,
) : ViewModel() {
    /** Exercise picked by hand; null follows the plan. */
    private val chosen = MutableStateFlow<Int?>(null)
    private val edited = MutableStateFlow<SetDraft?>(null)
    private val saving = Mutex()

    val state: StateFlow<SessionState> =
        combine(flow { emitAll(observeActiveWorkout()) }, chosen, edited, ghosts.rival) { workout, position, edit, rival ->
            if (workout == null) return@combine SessionState.Ended
            val current = workout.exercises.firstOrNull { it.position == position }
                ?: workout.exercises.firstOrNull { !it.isComplete }
                ?: workout.exercises.lastOrNull()
            val draft = edit ?: current?.nextSet()
            val race = if (rival == null || current == null || draft == null) null else rival.race(workout, current, draft)
            SessionState.Active(workout, current, draft, race)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Loading)

    val rest: StateFlow<RestPeriod?> = restTimer.rest.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val room: StateFlow<RoomState> = rooms.state

    private val mutableRecords = MutableSharedFlow<PerformedSet>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Each personal record, right when it is logged. */
    val records: SharedFlow<PerformedSet> = mutableRecords.asSharedFlow()

    private val mutableSubstitutes = MutableStateFlow<List<CoachItem>?>(null)

    /** Equivalents of the exercise on screen; null while nobody has asked for them. */
    val substitutes: StateFlow<List<CoachItem>?> = mutableSubstitutes.asStateFlow()

    /** It saves nothing, so meanwhile sets can still be logged. */
    fun findSubstitutes(exercise: SessionExercise) {
        val active = state.value as? SessionState.Active ?: return
        choose(exercise.position)
        viewModelScope.launch {
            mutableSubstitutes.value = withContext(Dispatchers.Default) {
                findSubstitutes(exercise.plan, active.workout.session.exercises)
            }
        }
    }

    fun closeSubstitutes() {
        mutableSubstitutes.value = null
    }

    /** The sets already done stay; the rest of the exercise changes. */
    fun substitute(other: CoachItem) = exclusively { active ->
        val current = active.current ?: return@exclusively
        val session = active.workout.session
        val changed = session.exercises.substitute(current.position, current.done.size, other.toRoutineExercise())
        workouts.updateExercises(session.id, changed)
        chosen.value = if (current.done.isEmpty()) current.position else current.position + 1
        edited.value = null
    }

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
        val set = draft.toSet(active.workout, current.exercise)
        val isInRoom = rooms.state.value is RoomState.Open
        val isRecord = isPersonalRecord(set, workouts.setsOf(set.exerciseId), current.exercise)
        workouts.add(listOf(set))
        if (isRecord) mutableRecords.tryEmit(set)
        if (isInRoom) rooms.announce(LiveSet(set.exerciseId, set.weightKg, draft.amount, set.rir, isRecord))
        edited.value = null
        if (current.done.size + 1 >= current.plan.sets) chosen.value = null
        val pending = active.workout.exercises.sumOf { (it.plan.sets - it.done.size).coerceAtLeast(0) }
        val wasExtra = current.isComplete
        if (pending > (if (wasExtra) 0 else 1)) {
            // A collapse in repetitions earns a longer rest.
            val seconds = current.copy(done = current.done + set).restSeconds
            restTimer.start(Duration.ofSeconds(seconds.toLong()))
            rooms.announceRest(seconds)
        }
    }

    private fun SetDraft.toSet(workout: ActiveWorkout, exercise: Exercise): PerformedSet {
        val isTimed = exercise.loadType == LoadType.DURATION
        return PerformedSet(
            sessionId = workout.session.id,
            exerciseId = exercise.id,
            completedAt = clock.instant(),
            bodyWeightKg = workout.bodyWeightKg,
            rir = rir,
            weightKg = weightKg,
            reps = if (isTimed) 0 else amount,
            durationSeconds = if (isTimed) amount else 0,
        )
    }

    private fun GhostRival.race(session: ActiveWorkout, current: SessionExercise, draft: SetDraft): GhostRace {
        val id = current.exercise.id
        // The same exercise may appear in two blocks of the plan; the ghost keeps all its sets together.
        val earlier = session.exercises.filter { it.position < current.position && it.exercise.id == id }.sumOf { it.done.size }
        val next = earlier + current.done.size
        return GhostRace(
            name = name,
            reference = workout.reference(id, next),
            next = workout.race(id, next, draft.toSet(session, current.exercise)),
            done = current.done.mapIndexed { index, set -> workout.race(id, earlier + index, set) },
        )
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
        endSocial()
        val id = active.workout.session.id
        if (active.totalSets == 0) {
            workouts.discardSession(id)
        } else {
            workouts.finishSession(id, clock.instant())
            circle.share(id)
        }
    }

    fun discard() = exclusively { active ->
        restTimer.stop()
        endSocial()
        workouts.discardSession(active.workout.session.id)
    }

    private suspend fun endSocial() {
        rooms.leave()
        ghosts.dismiss()
    }

    /**
     * Ignores taps that arrive while the previous one is still being saved. Once started it is completed: ending the
     * session closes the screen, and its scope with it, while there is still something to do.
     */
    private fun exclusively(action: suspend (SessionState.Active) -> Unit) {
        val active = state.value as? SessionState.Active ?: return
        if (!saving.tryLock()) return
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { action(active) }
            } finally {
                saving.unlock()
            }
        }
    }
}
