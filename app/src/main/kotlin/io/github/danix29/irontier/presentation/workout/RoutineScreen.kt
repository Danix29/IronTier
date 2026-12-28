package io.github.danix29.irontier.presentation.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton

/** A saved routine, detailed for today. */
@Composable
fun RoutineRoute(
    routineId: Long,
    onStart: (title: String, exercises: List<RoutineExercise>) -> Unit,
    onBack: () -> Unit,
    viewModel: WorkoutViewModel = hiltViewModel(),
) {
    LaunchedEffect(routineId) { viewModel.open(WorkoutSource.Saved(routineId)) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    val actions = remember(viewModel) { viewModel.actions() }
    val title = current.prepared.title.orEmpty()
    IronScreen(
        title = title,
        onBack = onBack,
        actions = {
            MainButton(
                stringResource(R.string.start),
                { onStart(title, current.prepared.day.toRoutineExercises()) },
                enabled = current.prepared.day.items.isNotEmpty(),
            )
        },
    ) {
        workoutDetail(current, actions)
    }
}

internal fun WorkoutViewModel.actions() = WorkoutActions(::setReadiness, ::setPeakMode, ::setShort, ::swap, ::restore)
