package io.github.danix29.irontier.presentation.routines

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.presentation.nav.RoutineEditorDestination
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RoutineForm(val id: Long, val name: String, val exercises: List<RoutineExercise>) {
    val isValid: Boolean get() = name.isNotBlank() && exercises.isNotEmpty()

    fun move(from: Int, to: Int): RoutineForm {
        if (from !in exercises.indices || to !in exercises.indices) return this
        return copy(exercises = exercises.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun replace(index: Int, exercise: RoutineExercise) =
        copy(exercises = exercises.toMutableList().also { it[index] = exercise })

    fun remove(index: Int) = copy(exercises = exercises.filterIndexed { i, _ -> i != index })
}

/** Moves one end of the range and pushes the other when they would cross. */
fun SetTarget.withMin(min: Int): SetTarget = min.coerceAtLeast(1).let { copy(range = it..maxOf(it, range.last)) }

fun SetTarget.withMax(max: Int): SetTarget = max.coerceAtLeast(1).let { copy(range = minOf(it, range.first)..it) }

data class RoutineEditorState(val form: RoutineForm, val catalog: Map<String, Exercise>, val hasChanges: Boolean)

@HiltViewModel
class RoutineEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val routines: RoutineRepository,
    exercises: ExerciseRepository,
    private val profiles: ProfileRepository,
) : ViewModel() {
    private val id = RoutineEditorDestination.from(savedState).routineId
    private val original = MutableStateFlow<RoutineForm?>(null)
    private val form = MutableStateFlow<RoutineForm?>(null)

    val state: StateFlow<RoutineEditorState?> = combine(form, original, exercises.exercises) { form, original, catalog ->
        form?.let { RoutineEditorState(it, catalog.associateBy { item -> item.id }, it != original) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            val stored = routines.routines.first().firstOrNull { it.id == id }
            val loaded = RoutineForm(stored?.id ?: Routine.NEW_ID, stored?.name.orEmpty(), stored?.exercises.orEmpty())
            original.value = loaded
            form.value = loaded
        }
    }

    fun change(changed: RoutineForm) {
        form.value = changed
    }

    fun add(exercise: Exercise) {
        viewModelScope.launch {
            val profile = profiles.profile.first() ?: return@launch
            form.update { it?.copy(exercises = it.exercises + SetPrescription.defaultFor(exercise, profile)) }
        }
    }

    fun save(onDone: () -> Unit) {
        val form = form.value?.takeIf { it.isValid } ?: return
        viewModelScope.launch {
            routines.save(Routine(form.name.trim(), form.exercises, form.id))
            onDone()
        }
    }
}
