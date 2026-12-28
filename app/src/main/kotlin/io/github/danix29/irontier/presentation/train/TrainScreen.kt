package io.github.danix29.irontier.presentation.train

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import io.github.danix29.irontier.presentation.components.Choice
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.PanelShape
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.Spanish
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.workout.WorkoutActions
import io.github.danix29.irontier.presentation.workout.WorkoutState
import io.github.danix29.irontier.presentation.workout.WorkoutViewModel
import io.github.danix29.irontier.presentation.workout.actions
import io.github.danix29.irontier.presentation.workout.workoutDetail
import kotlinx.coroutines.flow.map

enum class TrainTab { PLAN, ROUTINES }

class TrainActions(
    val start: (title: String, exercises: List<RoutineExercise>) -> Unit = { _, _ -> },
    val openRoutine: (routineId: Long) -> Unit = {},
    val openDay: (index: Int) -> Unit = {},
    val edit: (routineId: Long) -> Unit = {},
    val save: (Routine) -> Unit = {},
    val delete: (Routine) -> Unit = {},
    val workout: WorkoutActions = WorkoutActions(),
)

@Composable
fun TrainRoute(actions: TrainActions, viewModel: TrainViewModel = hiltViewModel(), workoutViewModel: WorkoutViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val workout by workoutViewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    val all = remember(actions, viewModel, workoutViewModel) {
        TrainActions(
            actions.start, actions.openRoutine, { workoutViewModel.open(WorkoutSource.PlanDay(it)) }, actions.edit,
            viewModel::save, viewModel::delete, workoutViewModel.actions(),
        )
    }
    TrainScreen(current, workout, all)
}

/** @param workout the day chosen in the plan, once it has been prepared. */
@Composable
fun TrainScreen(state: TrainState, workout: WorkoutState?, actions: TrainActions, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableStateOf(TrainTab.PLAN) }
    val tabs: @Composable () -> Unit = {
        Segmented(
            TrainTab.entries,
            tab,
            label = { stringResource(if (it == TrainTab.PLAN) R.string.tab_plan else R.string.tab_routines) },
            onSelect = { tab = it },
        )
    }
    when (tab) {
        TrainTab.PLAN -> PlanTab(state, workout, actions, tabs, modifier)
        TrainTab.ROUTINES -> RoutinesTab(state, actions, tabs, modifier)
    }
}

@Composable
private fun PlanTab(
    state: TrainState,
    workout: WorkoutState?,
    actions: TrainActions,
    tabs: @Composable () -> Unit,
    modifier: Modifier,
) {
    var chosen by rememberSaveable { mutableStateOf<Int?>(null) }
    val index = chosen?.takeIf { it in state.plan.days.indices } ?: state.suggestedDay
    val name = stringResource(state.plan.days[index].focus.label)
    var isSaved by rememberSaveable(index) { mutableStateOf(false) }
    val currentActions by rememberUpdatedState(actions)
    LaunchedEffect(index) { currentActions.openDay(index) }
    // The previous day stays out of the way while this one is being prepared.
    val ready = workout?.takeIf { it.source == WorkoutSource.PlanDay(index) }
    val exercises = ready?.prepared?.day?.toRoutineExercises().orEmpty()

    IronScreen(
        modifier,
        title = if (index == state.suggestedDay) stringResource(R.string.plan_today, name) else name,
        isTopLevel = true,
        actions = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.plan.days.forEachIndexed { i, it ->
                    Choice(stringResource(R.string.plan_day, i + 1, stringResource(it.focus.label)), i == index, { chosen = i })
                }
            }
            tabs()
            MainButton(stringResource(R.string.start_workout, name), { actions.start(name, exercises) }, enabled = exercises.isNotEmpty())
        },
    ) {
        if (ready == null) return@IronScreen
        if (exercises.isEmpty()) {
            item { Hint(stringResource(R.string.plan_no_exercises)) }
            return@IronScreen
        }
        workoutDetail(ready, actions.workout)
        if (state.plan.belowMinimum.isNotEmpty()) {
            item {
                val names = state.plan.belowMinimum.map { stringResource(it.label).lowercase(Spanish) }
                Hint(stringResource(R.string.plan_below_minimum, names.joinToString()), Modifier.padding(top = 12.dp))
            }
        }
        item {
            val savedName = stringResource(R.string.plan_copy_name, name)
            QuietButton(
                stringResource(if (isSaved) R.string.plan_copied else R.string.plan_copy),
                onClick = {
                    // The weight is worked out again every day.
                    actions.save(Routine(savedName, exercises.map { it.copy(weightKg = null) }))
                    isSaved = true
                },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                enabled = !isSaved,
            )
        }
    }
}

@Composable
private fun RoutinesTab(state: TrainState, actions: TrainActions, tabs: @Composable () -> Unit, modifier: Modifier) {
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var toDelete by remember { mutableStateOf<Routine?>(null) }
    val selected = state.routines.firstOrNull { it.id == selectedId }
    val freeTitle = stringResource(R.string.free_workout)

    IronScreen(
        modifier,
        title = stringResource(R.string.tab_routines),
        isTopLevel = true,
        headerAction = { IconAction(IronIcons.Add, stringResource(R.string.routine_new), { actions.edit(Routine.NEW_ID) }) },
        actions = {
            tabs()
            MainButton(
                if (selected == null) freeTitle else stringResource(R.string.prepare_workout, selected.name),
                onClick = { if (selected == null) actions.start(freeTitle, emptyList()) else actions.openRoutine(selected.id) },
            )
        },
    ) {
        if (state.routines.isEmpty()) {
            item { Hint(stringResource(R.string.routines_empty)) }
            item { QuietButton(stringResource(R.string.routine_new), { actions.edit(Routine.NEW_ID) }, Modifier.fillMaxWidth()) }
        }
        items(state.routines, key = { it.id }) { routine ->
            RoutinePanel(
                routine = routine,
                exercises = state.exercises,
                isSelected = routine.id == selectedId,
                onSelect = { selectedId = if (selectedId == routine.id) null else routine.id },
                actions = actions,
                onDelete = { toDelete = routine },
            )
        }
    }
    toDelete?.let { routine ->
        ConfirmDialog(
            title = stringResource(R.string.routine_delete_title, routine.name),
            text = stringResource(R.string.routine_delete_text),
            confirm = stringResource(R.string.delete),
            onConfirm = { actions.delete(routine) },
            onDismiss = { toDelete = null },
            isDestructive = true,
        )
    }
}

@Composable
private fun RoutinePanel(
    routine: Routine,
    exercises: Map<String, Exercise>,
    isSelected: Boolean,
    onSelect: () -> Unit,
    actions: TrainActions,
    onDelete: () -> Unit,
) {
    val copyName = stringResource(R.string.routine_copy_name, routine.name).take(Routine.MAX_NAME_LENGTH)
    Panel(
        Modifier.then(if (isSelected) Modifier.border(1.dp, IronColors.Chalk, PanelShape) else Modifier),
        onClick = onSelect,
    ) {
        Text(routine.name, style = MaterialTheme.typography.titleLarge)
        val names = routine.exercises.mapNotNull { exercises[it.exerciseId]?.name }
        Hint(names.joinToString().ifEmpty { stringResource(R.string.routine_empty) })
        AnimatedVisibility(isSelected) {
            FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton(stringResource(R.string.edit), { actions.edit(routine.id) })
                QuietButton(stringResource(R.string.duplicate), { actions.save(routine.duplicate(copyName)) })
                QuietButton(stringResource(R.string.delete), onDelete, color = IronColors.Error)
            }
        }
    }
}
