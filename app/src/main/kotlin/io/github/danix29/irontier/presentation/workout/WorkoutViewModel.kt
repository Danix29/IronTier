package io.github.danix29.irontier.presentation.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.Readiness
import io.github.danix29.irontier.domain.coach.TodayState
import io.github.danix29.irontier.domain.gym.TimeAdvice
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.usecase.PrepareWorkout
import io.github.danix29.irontier.domain.usecase.PreparedWorkout
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** @property swapped exercises the user put in the place of others. */
data class WorkoutState(
    val source: WorkoutSource,
    val prepared: PreparedWorkout,
    val today: TodayState,
    val timing: TimeAdvice,
    val swapped: Set<String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class WorkoutViewModel @Inject constructor(
    private val prepare: PrepareWorkout,
    profiles: ProfileRepository,
    workouts: WorkoutRepository,
    gyms: GymProfileRepository,
    coach: CoachRepository,
    baselines: BaselineRepository,
    routines: RoutineRepository,
    settings: SettingsRepository,
) : ViewModel() {
    /** @property swaps from the exercise that was there to the one chosen, in the order they were made. */
    private data class Request(
        val source: WorkoutSource? = null,
        val today: TodayState = TodayState(),
        val swaps: Map<String, String> = emptyMap(),
    )

    private val request = MutableStateFlow(Request())

    /** Whatever changes the advice. Preparing reads everything again, so only the fact that it changed matters. */
    private val changes: Flow<List<Any?>> = combine(
        listOf(
            profiles.profile, workouts.finishedStarts, gyms.activeGym, gyms.occupancyReports, gyms.sharedOccupancy,
            coach.coachSettings, baselines.marks, routines.routines, settings.settings,
        ),
    ) { it.toList() }.distinctUntilChanged()

    /** Null while it is being prepared or when it no longer exists. */
    val state: StateFlow<WorkoutState?> = combine(request, changes) { request, _ -> request }
        .mapLatest(::stateOf)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private suspend fun stateOf(request: Request): WorkoutState? {
        val source = request.source ?: return null
        val prepared = request.swaps.entries.fold(prepare(source, request.today) ?: return null) { workout, (from, to) ->
            val position = workout.day.items.indexOfFirst { it.exercise.id == from }
            if (position < 0) return@fold workout
            workout.substitutes(position).firstOrNull { it.exercise.id == to }?.let { workout.swap(position, it) } ?: workout
        }
        return WorkoutState(source, prepared, request.today, prepared.timing, request.swaps.values.toSet())
    }

    fun open(source: WorkoutSource) = request.update { if (it.source == source) it else it.copy(source = source, swaps = emptyMap()) }

    fun setReadiness(readiness: Readiness) = request.update { it.copy(today = it.today.copy(readiness = readiness)) }

    fun setPeakMode(isPeakMode: Boolean) = request.update { it.copy(today = it.today.copy(isPeakMode = isPeakMode)) }

    fun setShort(isShort: Boolean) = request.update { it.copy(today = it.today.copy(isShort = isShort)) }

    fun swap(item: CoachItem, other: CoachItem) = request.update { it.copy(swaps = it.swaps + (item.exercise.id to other.exercise.id)) }

    /** Brings back what the user had replaced with [item]. */
    fun restore(item: CoachItem) = request.update { current ->
        var swaps = current.swaps
        var id: String? = item.exercise.id
        while (id != null) {
            id = swaps.entries.firstOrNull { it.value == id }?.key?.also { swaps = swaps - it }
        }
        current.copy(swaps = swaps)
    }
}
