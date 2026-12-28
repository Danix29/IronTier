package io.github.danix29.irontier.presentation.routines

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.Stepper
import io.github.danix29.irontier.presentation.components.amountText
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.exercises.ExercisePicker
import io.github.danix29.irontier.presentation.nav.RoutineEditorDestination
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Duration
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

@Composable
fun RoutineEditorRoute(onBack: () -> Unit, onCreateExercise: () -> Unit, viewModel: RoutineEditorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var isPicking by rememberSaveable { mutableStateOf(false) }
    val current = state ?: return Loading()
    if (isPicking) {
        ExercisePicker(
            onPick = {
                viewModel.add(it)
                isPicking = false
            },
            onCreate = onCreateExercise,
            onBack = { isPicking = false },
        )
        return
    }
    RoutineEditorScreen(current, viewModel::change, { isPicking = true }, { viewModel.save(onBack) }, onBack)
}

@Composable
fun RoutineEditorScreen(
    state: RoutineEditorState,
    onChange: (RoutineForm) -> Unit,
    onAddExercise: () -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    val form = state.form
    var expanded by rememberSaveable { mutableStateOf<Int?>(null) }
    var isLeaving by rememberSaveable { mutableStateOf(false) }
    val leave = { if (state.hasChanges) isLeaving = true else onBack() }
    BackHandler(onBack = leave)

    IronScreen(
        Modifier.imePadding(),
        title = stringResource(if (form.id == Routine.NEW_ID) R.string.routine_new else R.string.routine_edit),
        onBack = leave,
        actions = {
            QuietButton(stringResource(R.string.add_exercise), onAddExercise, Modifier.fillMaxWidth())
            MainButton(stringResource(R.string.save), onSave, enabled = form.isValid)
        },
    ) {
        item {
            OutlinedTextField(
                form.name,
                { onChange(form.copy(name = it.take(Routine.MAX_NAME_LENGTH))) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                shape = ButtonShape,
            )
        }
        if (form.exercises.isEmpty()) item { Hint(stringResource(R.string.routine_editor_empty)) }
        itemsIndexed(form.exercises) { index, item ->
            RoutineExercisePanel(
                item = item,
                exercise = state.catalog[item.exerciseId],
                isExpanded = expanded == index,
                onToggle = { expanded = if (expanded == index) null else index },
                onChange = { onChange(form.replace(index, it)) },
                onMove = { step ->
                    val target = index + step
                    if (target in form.exercises.indices) {
                        onChange(form.move(index, target))
                        expanded = target
                    }
                },
                onRemove = {
                    onChange(form.remove(index))
                    expanded = null
                },
            )
        }
    }
    if (isLeaving) {
        ConfirmDialog(
            title = stringResource(R.string.unsaved_title),
            text = stringResource(R.string.unsaved_text),
            confirm = stringResource(R.string.unsaved_leave),
            onConfirm = onBack,
            onDismiss = { isLeaving = false },
            isDestructive = true,
        )
    }
}

@Composable
private fun RoutineExercisePanel(
    item: RoutineExercise,
    exercise: Exercise?,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onChange: (RoutineExercise) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    val loadType = exercise?.loadType ?: LoadType.EXTERNAL
    Panel(onClick = onToggle) {
        Text(exercise?.name ?: item.exerciseId, style = MaterialTheme.typography.titleMedium)
        Hint(
            pluralStringResource(R.plurals.sets_of, item.sets, item.sets, amountText(item.target.range, loadType)) + ", " +
                stringResource(R.string.rir_value, item.target.rir) + ", " +
                stringResource(R.string.rest_value, formatCountdown(Duration.ofSeconds(item.restSeconds.toLong()))),
        )
        AnimatedVisibility(isExpanded) {
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val step = if (loadType == LoadType.DURATION) 5 else 1
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stepper(
                        stringResource(R.string.sets),
                        item.sets.toString(),
                        { onChange(item.copy(sets = (item.sets - 1).coerceIn(RoutineExercise.SETS_RANGE))) },
                        { onChange(item.copy(sets = (item.sets + 1).coerceIn(RoutineExercise.SETS_RANGE))) },
                        Modifier.weight(1f),
                    )
                    Stepper(
                        stringResource(R.string.rir),
                        item.target.rir.toString(),
                        { onChange(item.copy(target = item.target.copy(rir = (item.target.rir - 1).coerceIn(RirChoices)))) },
                        { onChange(item.copy(target = item.target.copy(rir = (item.target.rir + 1).coerceIn(RirChoices)))) },
                        Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stepper(
                        stringResource(if (step == 1) R.string.reps_min else R.string.seconds_min),
                        item.target.range.first.toString(),
                        { onChange(item.copy(target = item.target.withMin(item.target.range.first - step))) },
                        { onChange(item.copy(target = item.target.withMin(item.target.range.first + step))) },
                        Modifier.weight(1f),
                    )
                    Stepper(
                        stringResource(if (step == 1) R.string.reps_max else R.string.seconds_max),
                        item.target.range.last.toString(),
                        { onChange(item.copy(target = item.target.withMax(item.target.range.last - step))) },
                        { onChange(item.copy(target = item.target.withMax(item.target.range.last + step))) },
                        Modifier.weight(1f),
                    )
                }
                Stepper(
                    stringResource(R.string.rest),
                    formatCountdown(Duration.ofSeconds(item.restSeconds.toLong())),
                    { onChange(item.copy(restSeconds = (item.restSeconds - 15).coerceIn(RoutineExercise.REST_RANGE_SECONDS))) },
                    { onChange(item.copy(restSeconds = (item.restSeconds + 15).coerceIn(RoutineExercise.REST_RANGE_SECONDS))) },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction(IronIcons.Up, stringResource(R.string.move_up), { onMove(-1) })
                    IconAction(IronIcons.Down, stringResource(R.string.move_down), { onMove(1) })
                    Spacer(Modifier.weight(1f))
                    QuietButton(stringResource(R.string.remove), onRemove, color = IronColors.Error)
                }
            }
        }
    }
}

private val RirChoices = 0..5
