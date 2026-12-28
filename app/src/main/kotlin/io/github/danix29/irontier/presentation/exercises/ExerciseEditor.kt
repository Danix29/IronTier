package io.github.danix29.irontier.presentation.exercises

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.nav.ExerciseEditorDestination
import io.github.danix29.irontier.presentation.theme.IronColors
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class ExerciseForm(
    val id: String? = null,
    val name: String = "",
    val mechanic: Mechanic = Mechanic.ISOLATION,
    val equipment: Equipment = Equipment.DUMBBELL,
    val loadType: LoadType = LoadType.EXTERNAL,
    val primary: Set<MuscleGroup> = emptySet(),
    val secondary: Set<MuscleGroup> = emptySet(),
) {
    val isValid: Boolean get() = name.isNotBlank() && primary.isNotEmpty()

    /** A muscle is either primary or secondary, never both. */
    fun togglePrimary(muscle: MuscleGroup) = copy(primary = primary.toggle(muscle), secondary = secondary - muscle)

    fun toggleSecondary(muscle: MuscleGroup) = copy(secondary = secondary.toggle(muscle), primary = primary - muscle)

    fun toExercise(newId: () -> String) = Exercise(
        id = id ?: newId(),
        name = name.trim(),
        mechanic = mechanic,
        equipment = equipment,
        loadType = loadType,
        stimulus = primary.associateWith { Exercise.PRIMARY_STIMULUS } + secondary.associateWith { Exercise.SECONDARY_STIMULUS },
        isCustom = true,
    )

    companion object {
        fun of(exercise: Exercise) = ExerciseForm(
            id = exercise.id,
            name = exercise.name,
            mechanic = exercise.mechanic,
            equipment = exercise.equipment,
            loadType = exercise.loadType,
            primary = exercise.primaryMuscles,
            secondary = exercise.stimulus.keys - exercise.primaryMuscles,
        )
    }
}

private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

@HiltViewModel
class ExerciseEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val exercises: ExerciseRepository,
) : ViewModel() {
    private val mutableForm = MutableStateFlow(ExerciseForm())
    val form: StateFlow<ExerciseForm> = mutableForm.asStateFlow()

    init {
        ExerciseEditorDestination.from(savedState).exerciseId?.let { id ->
            viewModelScope.launch {
                exercises.exercises.first().firstOrNull { it.id == id && it.isCustom }
                    ?.let { mutableForm.value = ExerciseForm.of(it) }
            }
        }
    }

    fun change(form: ExerciseForm) {
        mutableForm.value = form
    }

    fun save(onDone: () -> Unit) {
        val form = mutableForm.value
        if (!form.isValid) return
        viewModelScope.launch {
            exercises.save(form.toExercise { "custom_" + UUID.randomUUID() })
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = mutableForm.value.id ?: return
        viewModelScope.launch {
            exercises.delete(id)
            onDone()
        }
    }
}

@Composable
fun ExerciseEditorRoute(onBack: () -> Unit, viewModel: ExerciseEditorViewModel = hiltViewModel()) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    ExerciseEditorScreen(form, viewModel::change, { viewModel.save(onBack) }, { viewModel.delete(onBack) }, onBack)
}

@Composable
fun ExerciseEditorScreen(
    form: ExerciseForm,
    onChange: (ExerciseForm) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var isDeleting by remember { mutableStateOf(false) }
    IronScreen(
        Modifier.imePadding(),
        title = stringResource(if (form.id == null) R.string.exercise_new else R.string.exercise_edit),
        onBack = onBack,
        actions = { MainButton(stringResource(R.string.save), onSave, enabled = form.isValid) },
    ) {
        item {
            OutlinedTextField(
                form.name,
                { onChange(form.copy(name = it.take(MAX_NAME))) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.name)) },
                singleLine = true,
                shape = ButtonShape,
            )
        }
        item { SectionTitle(stringResource(R.string.primary_muscles)) }
        item {
            Choices(
                MuscleGroup.entries,
                { it in form.primary },
                { stringResource(it.label) },
                { onChange(form.togglePrimary(it)) },
            )
        }
        item { SectionTitle(stringResource(R.string.secondary_muscles)) }
        item {
            Choices(
                MuscleGroup.entries,
                { it in form.secondary },
                { stringResource(it.label) },
                { onChange(form.toggleSecondary(it)) },
            )
        }
        item { SectionTitle(stringResource(R.string.equipment)) }
        item {
            Choices(
                Equipment.entries,
                { it == form.equipment },
                { stringResource(it.label) },
                { onChange(form.copy(equipment = it)) },
            )
        }
        item { SectionTitle(stringResource(R.string.exercise_kind)) }
        item {
            Segmented(Mechanic.entries, form.mechanic, { stringResource(it.label) }, { onChange(form.copy(mechanic = it)) })
        }
        item { SectionTitle(stringResource(R.string.exercise_measure)) }
        item {
            Choices(
                LoadType.entries,
                { it == form.loadType },
                { stringResource(it.label) },
                { onChange(form.copy(loadType = it)) },
            )
        }
        item { Hint(stringResource(R.string.custom_exercise_note), Modifier.padding(top = 12.dp)) }
        if (form.id != null) {
            item {
                QuietButton(
                    stringResource(R.string.exercise_delete),
                    { isDeleting = true },
                    Modifier.fillMaxWidth(),
                    color = IronColors.Error,
                )
            }
        }
    }
    if (isDeleting) {
        ConfirmDialog(
            title = stringResource(R.string.exercise_delete_title, form.name),
            text = stringResource(R.string.exercise_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = onDelete,
            onDismiss = { isDeleting = false },
            isDestructive = true,
        )
    }
}

private const val MAX_NAME = 60

/** The user's own exercises, to edit or delete them. */
@Composable
fun CustomExercisesRoute(
    onEdit: (id: String?) -> Unit,
    onBack: () -> Unit,
    viewModel: ExercisePickerViewModel = hiltViewModel(),
) {
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    ExerciseCatalogScreen(
        stringResource(R.string.custom_exercises),
        exercises.filter { it.isCustom },
        onPick = { onEdit(it.id) },
        onCreate = { onEdit(null) },
        onBack = onBack,
    )
}
