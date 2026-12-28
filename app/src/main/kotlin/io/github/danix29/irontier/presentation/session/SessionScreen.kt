package io.github.danix29.irontier.presentation.session

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.LoadText
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.session.SessionExercise
import io.github.danix29.irontier.domain.session.SetDraft
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Choice
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.IronSheet
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.NumberDialog
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.Stepper
import io.github.danix29.irontier.presentation.components.amountText
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.exercises.ExercisePicker
import io.github.danix29.irontier.presentation.motion.LocalChalk
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import io.github.danix29.irontier.presentation.workout.CoolDownPanel
import io.github.danix29.irontier.presentation.workout.SubstituteSheet
import io.github.danix29.irontier.presentation.workout.TechniqueSheet
import io.github.danix29.irontier.presentation.workout.paceText
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

@Composable
fun SessionRoute(
    onBack: () -> Unit,
    onEnded: () -> Unit,
    onCreateExercise: () -> Unit,
    onOpenRoom: () -> Unit,
    viewModel: SessionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val rest by viewModel.rest.collectAsStateWithLifecycle()
    val room by viewModel.room.collectAsStateWithLifecycle()
    val substitutes by viewModel.substitutes.collectAsStateWithLifecycle()
    var isPicking by rememberSaveable { mutableStateOf(false) }
    var record by remember { mutableStateOf<PerformedSet?>(null) }
    LaunchedEffect(state) { if (state == SessionState.Ended) onEnded() }
    LaunchedEffect(viewModel) { viewModel.records.collect { record = it } }

    val active = state as? SessionState.Active ?: return Loading()
    NotificationPermissionRequest()
    if (isPicking) {
        ExercisePicker(
            onPick = {
                viewModel.addExercise(it)
                isPicking = false
            },
            onCreate = onCreateExercise,
            onBack = { isPicking = false },
        )
        return
    }
    val currentOnOpenRoom by rememberUpdatedState(onOpenRoom)
    val actions = remember(viewModel) {
        SessionActions(
            choose = viewModel::choose,
            edit = viewModel::edit,
            logSet = viewModel::logSet,
            undo = viewModel::undo,
            extendRest = viewModel::extendRest,
            skipRest = viewModel::skipRest,
            pickExercise = { isPicking = true },
            changeSets = viewModel::changeSets,
            removeExercise = viewModel::removeExercise,
            finish = viewModel::finish,
            discard = viewModel::discard,
            openRoom = { currentOnOpenRoom() },
            findSubstitutes = viewModel::findSubstitutes,
            substitute = viewModel::substitute,
            closeSubstitutes = viewModel::closeSubstitutes,
        )
    }
    SessionScreen(active, rest, viewModel::now, actions, onBack, room = room, substitutes = substitutes, record = record, onRecordShown = { record = null })
}

class SessionActions(
    val choose: (Int) -> Unit = {},
    val edit: (SetDraft) -> Unit = {},
    val logSet: () -> Unit = {},
    val undo: () -> Unit = {},
    val extendRest: (seconds: Long) -> Unit = {},
    val skipRest: () -> Unit = {},
    val pickExercise: () -> Unit = {},
    val changeSets: (SessionExercise, Int) -> Unit = { _, _ -> },
    val removeExercise: (SessionExercise) -> Unit = {},
    val finish: () -> Unit = {},
    val discard: () -> Unit = {},
    val openRoom: () -> Unit = {},
    val findSubstitutes: (SessionExercise) -> Unit = {},
    val substitute: (CoachItem) -> Unit = {},
    val closeSubstitutes: () -> Unit = {},
)

@Composable
fun SessionScreen(
    state: SessionState.Active,
    rest: RestPeriod?,
    now: () -> Instant,
    actions: SessionActions,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    room: RoomState = RoomState.Closed(),
    substitutes: List<CoachItem>? = null,
    record: PerformedSet? = null,
    onRecordShown: () -> Unit = {},
) {
    val remaining = rememberRemaining(rest, now)
    // Only the start and the end of the rest concern the whole screen, not each second.
    val isResting by remember(remaining) { derivedStateOf { remaining.value > Duration.ZERO } }
    var showsList by rememberSaveable { mutableStateOf(false) }
    var isFinishing by rememberSaveable { mutableStateOf(false) }
    var isDiscarding by rememberSaveable { mutableStateOf(false) }
    var showsTechnique by rememberSaveable { mutableStateOf(false) }
    val current = state.current
    val chalk = LocalChalk.current
    val ring = remember { arrayOf(Offset.Zero) }
    LaunchedEffect(rest) {
        if (remaining.value == Duration.ZERO) return@LaunchedEffect
        snapshotFlow { remaining.value }.first { it == Duration.ZERO }
        chalk.puff(ring[0], REST_CHALK, isRing = true)
    }
    val list = rememberLazyListState()
    val done = current?.done?.size ?: 0
    val arrivals = remember(current?.position) { Arrivals(done) }.apply { limit(done) }
    val seen = remember(current?.position) { arrayOf(done) }
    LaunchedEffect(done) {
        // The sets are under the plan of the exercise, so with a small screen the new one could be out of sight.
        if (done > seen[0]) list.animateScrollToItem(list.layoutInfo.totalItemsCount - 1)
        seen[0] = done
    }
    val shake = remember { Animatable(0f) }

    IronScreen(
        modifier.graphicsLayer { translationY = shake.value.dp.toPx() },
        listState = list,
        title = state.workout.session.title.ifEmpty { stringResource(R.string.free_workout) },
        onBack = onBack,
        headerAction = {
            TextButton({ isFinishing = true }) {
                Text(stringResource(R.string.finish), color = IronColors.Chalk)
            }
        },
        actions = {
            when {
                rest != null && isResting -> RestPanel(rest, { remaining.value }, actions, { ring[0] = it })
                state.isComplete && current?.isComplete == true ->
                    MainButton(stringResource(R.string.finish_session), { isFinishing = true })
                current != null && state.draft != null -> SetInput(current, state.draft, state.workout.bodyWeightKg, actions)
                else -> MainButton(stringResource(R.string.add_exercise), actions.pickExercise)
            }
            if (current != null) ExerciseSwitcher(state.workout.exercises, current, actions.choose, { showsList = true })
        },
    ) {
        if (room is RoomState.Open) item { RoomLine(room, actions.openRoom) }
        if (current == null) {
            item { Hint(stringResource(R.string.session_empty)) }
        } else {
            exerciseDetail(current, state, actions, arrivals, { showsTechnique = true })
            if (state.isComplete) item { CoolDownPanel(state.workout.coolDown) }
            item { ExactAlarmNotice() }
        }
    }

    if (record != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = BiasAlignment(0f, -0.2f)) { RecordStamp(record, shake, onRecordShown) }
    }
    if (showsList) ExerciseList(state, actions, { isDiscarding = true }, { showsList = false })
    if (current != null && showsTechnique) TechniqueSheet(current.exercise, { showsTechnique = false }, current.breathing)
    if (current != null && substitutes != null) {
        SubstituteSheet(current.exercise, substitutes, state.workout.bodyWeightKg, actions.substitute, actions.closeSubstitutes)
    }
    if (isFinishing) {
        val minutes = Duration.between(state.workout.session.startedAt, now()).toMinutes().toInt()
        ConfirmDialog(
            title = stringResource(R.string.finish_title),
            text = if (state.totalSets == 0) {
                stringResource(R.string.finish_empty)
            } else {
                pluralStringResource(R.plurals.finish_summary, state.totalSets, state.totalSets, minutes)
            },
            confirm = stringResource(R.string.finish),
            onConfirm = actions.finish,
            onDismiss = { isFinishing = false },
        )
    }
    if (isDiscarding) {
        ConfirmDialog(
            title = stringResource(R.string.discard_title),
            text = stringResource(R.string.discard_text),
            confirm = stringResource(R.string.discard),
            onConfirm = actions.discard,
            onDismiss = { isDiscarding = false },
            isDestructive = true,
        )
    }
}

private fun LazyListScope.exerciseDetail(
    current: SessionExercise,
    state: SessionState.Active,
    actions: SessionActions,
    arrivals: Arrivals,
    onTechnique: () -> Unit,
) {
    val exercise = current.exercise
    val race = state.race
    item {
        Text(exercise.name, style = MaterialTheme.typography.displaySmall)
        Hint(
            stringResource(
                R.string.session_target,
                (current.done.size + 1).coerceAtMost(maxOf(current.plan.sets, current.done.size)),
                current.plan.sets,
                amountText(current.plan.target.range, exercise.loadType),
                current.plan.target.rir,
            ),
        )
        Hint(paceText(current.plan.tempo, current.plan.restSeconds))
        current.plan.superset?.let { Hint(stringResource(R.string.superset, it), color = IronColors.Chalk) }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(stringResource(R.string.busy_station), { actions.findSubstitutes(current) }, enabled = !current.isComplete)
            QuietButton(stringResource(R.string.technique), onTechnique)
        }
    }
    if (race != null) item { GhostPanel(race) }
    if (current.previous.isNotEmpty()) {
        item {
            val sets = current.previous.map { setText(it) }
            Hint(stringResource(R.string.session_previous, sets.joinToString(separator = ",  ")))
        }
    }
    if (current.done.isEmpty() && current.rampSets.isNotEmpty()) {
        item {
            val steps = current.rampSets.map { step ->
                val load = step.weightKg?.let { stringResource(R.string.kilograms, formatDecimal(it)) } ?: "${step.percent} %"
                stringResource(R.string.ramp_step, load, step.reps)
            }
            Panel {
                Text(stringResource(R.string.ramp_title), style = MaterialTheme.typography.titleSmall)
                Hint(steps.joinToString(separator = ",  "))
            }
        }
    }
    itemsIndexed(current.done) { index, set ->
        Row(
            Modifier.arriving(arrivals, index).fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${index + 1}",
                Modifier.width(32.dp),
                style = MaterialTheme.typography.titleLarge,
                color = IronColors.ChalkMuted,
            )
            Column(Modifier.weight(1f)) {
                Text(setText(set), style = MaterialTheme.typography.titleLarge)
                race?.done?.getOrNull(index)?.let { Hint(deltaText(it), color = it.lead.color) }
            }
            Hint(stringResource(R.string.rir_value, set.rir))
            if (index == current.done.lastIndex) {
                IconAction(IronIcons.Undo, stringResource(R.string.undo_set), actions.undo)
            } else {
                Spacer(Modifier.width(48.dp))
            }
        }
    }
}

@Composable
private fun ColumnScope.SetInput(current: SessionExercise, draft: SetDraft, bodyWeightKg: Double, actions: SessionActions) {
    val exercise = current.exercise
    val isTimed = exercise.loadType == LoadType.DURATION
    val amountStep = if (isTimed) 5 else 1
    val amountLabel = stringResource(if (isTimed) R.string.seconds else R.string.reps)
    val weightLabel = stringResource(if (exercise.loadType == LoadType.EXTERNAL) R.string.weight_kg else R.string.extra_kg)
    var editsWeight by remember { mutableStateOf(false) }
    var editsAmount by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val chalk = LocalChalk.current
    val button = remember { arrayOf(Offset.Zero) }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stepper(
            weightLabel,
            formatDecimal(draft.weightKg),
            onMinus = { actions.edit(draft.copy(weightKg = current.lighterThan(draft.weightKg))) },
            onPlus = { actions.edit(draft.copy(weightKg = current.heavierThan(draft.weightKg))) },
            modifier = Modifier.weight(1f),
            onEdit = { editsWeight = true },
        )
        Stepper(
            amountLabel,
            draft.amount.toString(),
            onMinus = { actions.edit(draft.copy(amount = (draft.amount - amountStep).coerceAtLeast(1))) },
            onPlus = { actions.edit(draft.copy(amount = draft.amount + amountStep)) },
            modifier = Modifier.weight(1f),
            onEdit = { editsAmount = true },
        )
    }
    LoadText.howToLoad(exercise, draft.weightKg, bodyWeightKg, current.loads)?.let {
        Hint(it, Modifier.align(Alignment.CenterHorizontally))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Hint(stringResource(R.string.rir), Modifier.padding(end = 6.dp))
        (0..MAX_RIR_SHOWN).forEach { rir ->
            Choice(
                rir.toString(),
                selected = draft.rir == rir,
                onClick = { actions.edit(draft.copy(rir = rir)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    MainButton(
        stringResource(R.string.log_set),
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            chalk.puff(button[0], SET_CHALK)
            actions.logSet()
        },
        modifier = Modifier.onGloballyPositioned { button[0] = it.boundsInRoot().topCenter },
    )
    if (editsWeight) {
        NumberDialog(
            weightLabel,
            formatDecimal(draft.weightKg),
            isValid = { it in 0.0..PerformedSet.MAX_WEIGHT_KG },
            onConfirm = { actions.edit(draft.copy(weightKg = it)) },
            onDismiss = { editsWeight = false },
        )
    }
    if (editsAmount) {
        NumberDialog(
            amountLabel,
            draft.amount.toString(),
            isValid = { it in 1.0..MAX_AMOUNT && it % 1.0 == 0.0 },
            onConfirm = { actions.edit(draft.copy(amount = it.toInt())) },
            onDismiss = { editsAmount = false },
        )
    }
}

/** @param onRing where the center of the ring is, in pixels of the window. */
@Composable
private fun RestPanel(rest: RestPeriod, remainingNow: () -> Duration, actions: SessionActions, onRing: (Offset) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            RestRing(remainingNow(), rest.total, Modifier.onGloballyPositioned { onRing(it.boundsInRoot().center) })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.resting), style = MaterialTheme.typography.headlineSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuietButton(stringResource(R.string.rest_less), { actions.extendRest(-REST_STEP) }, Modifier.weight(1f))
                    QuietButton(stringResource(R.string.rest_more), { actions.extendRest(REST_STEP) }, Modifier.weight(1f))
                }
            }
        }
        MainButton(stringResource(R.string.rest_skip), actions.skipRest)
    }
}

@Composable
private fun ExerciseSwitcher(
    exercises: List<SessionExercise>,
    current: SessionExercise,
    onChoose: (Int) -> Unit,
    onOpenList: () -> Unit,
) {
    val index = exercises.indexOf(current)
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconAction(
            IronIcons.Back,
            stringResource(R.string.previous_exercise),
            { onChoose(exercises[index - 1].position) },
            enabled = index > 0,
        )
        TextButton(onOpenList, Modifier.weight(1f).heightIn(min = 48.dp)) {
            Text(stringResource(R.string.exercise_position, index + 1, exercises.size), color = IronColors.Chalk)
        }
        IconAction(
            IronIcons.Forward,
            stringResource(R.string.next_exercise),
            { onChoose(exercises[index + 1].position) },
            enabled = index < exercises.lastIndex,
        )
    }
}

@Composable
private fun ExerciseList(state: SessionState.Active, actions: SessionActions, onDiscard: () -> Unit, onDismiss: () -> Unit) {
    IronSheet(onDismiss) {
        items(state.workout.exercises, key = { it.position }) { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clip(ButtonShape)
                    .clickable {
                        actions.choose(item.position)
                        onDismiss()
                    }
                    .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    item.exercise.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (item.isComplete) IronColors.ChalkMuted else IronColors.Chalk,
                )
                Text("${item.done.size}/${item.plan.sets}", style = MaterialTheme.typography.titleLarge)
                IconAction(
                    IronIcons.Remove,
                    stringResource(R.string.remove_one_set, item.exercise.name),
                    { actions.changeSets(item, item.plan.sets - 1) },
                    enabled = item.plan.sets > maxOf(1, item.done.size),
                )
                IconAction(
                    IronIcons.Add,
                    stringResource(R.string.add_one_set, item.exercise.name),
                    { actions.changeSets(item, item.plan.sets + 1) },
                )
                IconAction(
                    IronIcons.Close,
                    stringResource(R.string.remove_exercise, item.exercise.name),
                    { actions.removeExercise(item) },
                    enabled = item.done.isEmpty(),
                )
            }
        }
        item {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuietButton(
                    stringResource(R.string.discard_session),
                    {
                        onDismiss()
                        onDiscard()
                    },
                    Modifier.weight(1f),
                    color = IronColors.Error,
                )
                QuietButton(
                    stringResource(R.string.add_exercise),
                    {
                        onDismiss()
                        actions.pickExercise()
                    },
                    Modifier.weight(1f),
                )
            }
        }
    }
}

/** Time left, updated once per second and only while the screen is visible. Zero when there is no rest. */
@Composable
private fun rememberRemaining(rest: RestPeriod?, now: () -> Instant): State<Duration> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val remaining = remember(rest) { mutableStateOf(rest?.remaining(now()) ?: Duration.ZERO) }
    LaunchedEffect(rest, lifecycle) {
        if (rest == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val left = rest.remaining(now())
                remaining.value = left
                if (left == Duration.ZERO) break
                delay((left.toMillis() - 1) % 1000 + 1) // Wakes up right when the displayed second changes.
            }
        }
    }
    return remaining
}

private const val MAX_RIR_SHOWN = 5
private const val MAX_AMOUNT = 3600.0
private const val REST_STEP = 15L
private const val SET_CHALK = 46
private const val REST_CHALK = 44
