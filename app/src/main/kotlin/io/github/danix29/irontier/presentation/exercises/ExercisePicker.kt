package io.github.danix29.irontier.presentation.exercises

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Choice
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.Spanish
import io.github.danix29.irontier.presentation.components.label
import java.text.Normalizer
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ExercisePickerViewModel @Inject constructor(exercises: ExerciseRepository) : ViewModel() {
    val exercises: StateFlow<List<Exercise>> =
        exercises.exercises.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** Ignores case and accents, so "triceps" finds "tríceps". */
fun filterExercises(exercises: List<Exercise>, query: String, muscle: MuscleGroup?): List<Exercise> {
    val words = query.normalized().split(' ').filter { it.isNotEmpty() }
    return exercises.filter { exercise ->
        val name = exercise.name.normalized()
        (muscle == null || muscle in exercise.primaryMuscles) && words.all { it in name }
    }
}

private val Accents = Regex("\\p{Mn}+")

private fun String.normalized(): String = Normalizer.normalize(lowercase(Spanish), Normalizer.Form.NFD).replace(Accents, "")

@Composable
fun ExercisePicker(
    onPick: (Exercise) -> Unit,
    onCreate: (() -> Unit)?,
    onBack: () -> Unit,
    viewModel: ExercisePickerViewModel = hiltViewModel(),
) {
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    ExerciseCatalogScreen(stringResource(R.string.pick_exercise), exercises, onPick, onCreate, onBack)
}

@Composable
fun ExerciseCatalogScreen(
    title: String,
    exercises: List<Exercise>,
    onPick: (Exercise) -> Unit,
    onCreate: (() -> Unit)?,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    val found = remember(exercises, query, muscle) { filterExercises(exercises, query, muscle) }

    IronScreen(
        Modifier.imePadding(),
        title = title,
        onBack = onBack,
        actions = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MuscleGroup.entries.forEach {
                    Choice(stringResource(it.label), it == muscle, { muscle = if (muscle == it) null else it })
                }
            }
            OutlinedTextField(
                query,
                { query = it },
                Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_exercise)) },
                singleLine = true,
                shape = ButtonShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        },
    ) {
        items(found, key = { it.id }) { exercise ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(ButtonShape)
                    .clickable { onPick(exercise) }
                    .padding(vertical = 8.dp),
            ) {
                Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                val muscles = exercise.primaryMuscles.map { stringResource(it.label) }
                Hint((muscles + stringResource(exercise.equipment.label)).joinToString())
            }
        }
        if (found.isEmpty()) item { Hint(stringResource(R.string.search_empty)) }
        if (onCreate != null) item { QuietButton(stringResource(R.string.create_exercise), onCreate, Modifier.fillMaxWidth()) }
    }
}
