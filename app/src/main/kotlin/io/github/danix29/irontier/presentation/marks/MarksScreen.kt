package io.github.danix29.irontier.presentation.marks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.body.BaselineEvaluator
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.body.VariantLoad
import io.github.danix29.irontier.domain.coach.LoadMath
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.IronSheet
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.NumberField
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.exercises.ExercisePicker
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property oneRepMaxKg estimated from the mark, body weight included. Only for exercises that load a bar or a machine. */
data class MarkRow(val exercise: Exercise, val mark: BaselineMark?, val oneRepMaxKg: Double?)

@HiltViewModel
class MarksViewModel @Inject constructor(
    private val baselines: BaselineRepository,
    exercises: ExerciseRepository,
    profiles: ProfileRepository,
    private val clock: Clock,
) : ViewModel() {
    val rows: StateFlow<List<MarkRow>?> = combine(
        baselines.marks,
        exercises.exercises,
        profiles.profile,
    ) { marks, exercises, profile ->
        val catalog = exercises.associateBy { it.id }
        val byExercise = marks.associateBy { it.exerciseId }
        (KEY_EXERCISES + byExercise.keys).distinct().mapNotNull { id ->
            val exercise = catalog[id] ?: return@mapNotNull null
            val mark = byExercise[id]
            val max = if (mark == null || profile == null || exercise.loadType != LoadType.EXTERNAL) null else mark.max(exercise, profile.weightKg)
            MarkRow(exercise, mark, max)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun BaselineMark.max(exercise: Exercise, bodyWeightKg: Double) = BaselineEvaluator.oneRepMaxKg(this, exercise, bodyWeightKg)

    fun now(): Instant = clock.instant()

    fun save(mark: BaselineMark) {
        viewModelScope.launch { baselines.saveMark(mark) }
    }

    fun delete(exerciseId: String) {
        viewModelScope.launch { baselines.deleteMark(exerciseId) }
    }

    companion object {
        val KEY_EXERCISES = listOf(
            "back_squat", "bench_press", "deadlift", "overhead_press", "barbell_row",
            "push_up", "pull_up", "dip", "split_squat", "plank",
        )
    }
}

/** @param onContinue on the first run, the way into the app; null when it was opened from the settings. */
@Composable
fun MarksRoute(onBack: (() -> Unit)?, onContinue: (() -> Unit)? = null, viewModel: MarksViewModel = hiltViewModel()) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    var isPicking by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<Exercise?>(null) }
    val current = rows ?: return Loading()
    if (isPicking) {
        ExercisePicker(
            onPick = {
                picked = it
                editing = it.id
                isPicking = false
            },
            onCreate = null,
            onBack = { isPicking = false },
        )
        return
    }
    MarksScreen(current, { editing = it.id }, { isPicking = true }, onBack, onContinue)
    val row = current.firstOrNull { it.exercise.id == editing } ?: picked?.takeIf { it.id == editing }?.let { MarkRow(it, null, null) }
    if (row != null) {
        MarkSheet(row, viewModel::now, viewModel::save, { viewModel.delete(row.exercise.id) }, { editing = null })
    }
}

@Composable
fun MarksScreen(
    rows: List<MarkRow>,
    onEdit: (Exercise) -> Unit,
    onPick: () -> Unit,
    onBack: (() -> Unit)?,
    onContinue: (() -> Unit)?,
) {
    IronScreen(
        title = stringResource(if (onContinue == null) R.string.marks else R.string.marks_welcome),
        onBack = onBack,
        actions = {
            QuietButton(stringResource(R.string.mark_other), onPick, Modifier.fillMaxWidth())
            if (onContinue != null) MainButton(stringResource(R.string.continue_action), onContinue)
        },
    ) {
        item { Hint(stringResource(R.string.marks_intro)) }
        items(rows, key = { it.exercise.id }) { row ->
            Panel(onClick = { onEdit(row.exercise) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(row.exercise.name, style = MaterialTheme.typography.titleMedium)
                        row.oneRepMaxKg?.let { Hint(stringResource(R.string.mark_max, formatDecimal((it * 2).roundToInt() / 2.0))) }
                        row.mark?.variant?.let { Hint(it.label) }
                    }
                    if (row.mark == null) {
                        Hint(stringResource(R.string.mark_none))
                    } else {
                        Text(markText(row.mark), style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
        item { Hint(stringResource(R.string.marks_note)) }
    }
}

@Composable
private fun markText(mark: BaselineMark): String {
    if (mark.variant?.load == VariantLoad.ASSISTANCE) {
        return stringResource(R.string.mark_assisted, mark.reps.toString(), formatDecimal(mark.weightKg))
    }
    return setText(mark.weightKg, mark.reps, mark.durationSeconds)
}

@Composable
private fun MarkSheet(
    row: MarkRow,
    now: () -> Instant,
    onSave: (BaselineMark) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var form by remember(row.exercise.id) { mutableStateOf(MarkForm.of(row.exercise, row.mark)) }
    val mark = form.toMark(now())
    IronSheet(onDismiss) {
        item { Text(row.exercise.name, style = MaterialTheme.typography.headlineSmall) }
        val variants = CalisthenicsVariant.of(row.exercise.id)
        if (variants.isNotEmpty()) {
            item {
                Choices(variants, { it == form.variant }, { it.label }, { form = form.copy(variant = it) }, Modifier.padding(vertical = 8.dp))
            }
        }
        item {
            Row(Modifier.imePadding(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (form.asksWeight) {
                    NumberField(form.weight, form.weightLabel, { form = form.copy(weight = it) }, Modifier.weight(1f), isDecimal = true)
                }
                NumberField(
                    form.amount, if (form.isTimed) R.string.seconds else R.string.reps, { form = form.copy(amount = it) }, Modifier.weight(1f), 4,
                )
            }
        }
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MainButton(
                    stringResource(R.string.save),
                    {
                        mark?.let(onSave)
                        onDismiss()
                    },
                    enabled = mark != null,
                )
                if (row.mark != null) {
                    QuietButton(
                        stringResource(R.string.mark_delete),
                        {
                            onDelete()
                            onDismiss()
                        },
                        Modifier.fillMaxWidth(),
                        color = IronColors.Error,
                    )
                }
            }
        }
    }
}

private val MarkForm.weightLabel: Int
    get() = when {
        variant?.load == VariantLoad.ASSISTANCE -> R.string.mark_assistance
        variant != null -> R.string.mark_added
        LoadMath.dumbbells(exercise) == 2 -> R.string.mark_weight_both
        else -> R.string.mark_weight
    }
