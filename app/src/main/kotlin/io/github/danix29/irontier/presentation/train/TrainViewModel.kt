package io.github.danix29.irontier.presentation.train

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.routine.NextDaySelector
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.WeeklyPlan
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrainState(
    val plan: WeeklyPlan,
    /** Day whose muscles are the freshest. */
    val suggestedDay: Int,
    val routines: List<Routine>,
    val exercises: Map<String, Exercise>,
)

@HiltViewModel
class TrainViewModel @Inject constructor(
    private val generatePlan: GenerateWeeklyPlan,
    observeAnatomyMap: ObserveAnatomyMap,
    exercises: ExerciseRepository,
    settings: SettingsRepository,
    private val routines: RoutineRepository,
) : ViewModel() {
    val state: StateFlow<TrainState?> = flow {
        emitAll(
            combine(
                observeAnatomyMap(),
                exercises.exercises,
                settings.settings,
                routines.routines,
            ) { map, catalog, settings, routines ->
                // The map changes with the profile and with every set, the same inputs the plan has.
                val plan = map?.let { generatePlan(settings.equipment) } ?: return@combine null
                val suggested = NextDaySelector.select(plan, map.recovery)
                TrainState(plan, plan.days.indexOf(suggested).coerceAtLeast(0), routines, catalog.associateBy { it.id })
            },
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(routine: Routine) {
        viewModelScope.launch { routines.save(routine) }
    }

    fun delete(routine: Routine) {
        viewModelScope.launch { routines.delete(routine.id) }
    }
}
