package io.github.danix29.irontier.presentation.workout

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.CoachedWarmUp
import io.github.danix29.irontier.domain.coach.LoadText
import io.github.danix29.irontier.domain.coach.Readiness
import io.github.danix29.irontier.domain.coach.SessionTime
import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.ToggleRow
import io.github.danix29.irontier.presentation.components.amountText
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Duration

class WorkoutActions(
    val setReadiness: (Readiness) -> Unit = {},
    val setPeakMode: (Boolean) -> Unit = {},
    val setShort: (Boolean) -> Unit = {},
    val swap: (CoachItem, CoachItem) -> Unit = { _, _ -> },
    val restore: (CoachItem) -> Unit = {},
)

/** The whole session before starting it: when to go, how long it takes and exactly what to do. */
fun LazyListScope.workoutDetail(state: WorkoutState, actions: WorkoutActions) {
    val prepared = state.prepared
    val day = prepared.day
    item(key = "crowd") { CrowdCard(prepared.context.gym, state.timing, state.today.isPeakMode, actions.setPeakMode) }
    item(key = "time") { TimePanel(day.time) }
    item(key = "readiness") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Hint(stringResource(R.string.readiness_question))
            Segmented(Readiness.entries, state.today.readiness, { stringResource(it.label) }, actions.setReadiness)
            // A routine written by the user is done as it is.
            if (state.source is WorkoutSource.PlanDay) {
                ToggleRow(stringResource(R.string.short_session), stringResource(R.string.short_session_detail), state.today.isShort, actions.setShort)
            }
        }
    }
    if (day.advice.isNotEmpty()) {
        item(key = "advice") { Hint(day.advice.joinToString(separator = " ") { it.text }) }
    }
    item(key = "warm_up") { WarmUpPanel(day.warmUp, day.items.associate { it.exercise.id to it.exercise.name }) }
    itemsIndexed(day.items, key = { index, item -> "$index:${item.exercise.id}" }) { position, item ->
        ExerciseCard(
            item = item,
            state = state,
            substitutes = { prepared.substitutes(position) },
            onSwap = { actions.swap(item, it) },
            onRestore = if (item.exercise.id in state.swapped) ({ actions.restore(item) }) else null,
        )
    }
    if (day.warmUp.coolDown.isNotEmpty()) item(key = "cool_down") { CoolDownPanel(day.warmUp.coolDown) }
}

@Composable
internal fun CoolDownPanel(stretches: List<String>) {
    Panel {
        Text(stringResource(R.string.cool_down), style = MaterialTheme.typography.titleMedium)
        stretches.forEach { Hint(it) }
    }
}

@Composable
private fun TimePanel(time: SessionTime) {
    val parts = listOf(
        time.warmUpSeconds to IronColors.ChalkMuted,
        time.workSeconds to IronColors.Chalk,
        time.restSeconds to IronColors.Untrained,
        time.setupSeconds to IronColors.Edge,
    )
    val minutes = parts.map { (it.first + 30) / 60 }
    Panel {
        Text(stringResource(R.string.time_total, time.totalMinutes), style = MaterialTheme.typography.headlineSmall)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp).height(8.dp).clip(CircleShape),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            parts.filter { it.first > 0 }.forEach { (seconds, color) ->
                Box(Modifier.weight(seconds.toFloat()).height(8.dp).background(color))
            }
        }
        Hint(stringResource(R.string.time_parts, minutes[0], minutes[1], minutes[2], minutes[3]))
    }
}

@Composable
private fun WarmUpPanel(warmUp: CoachedWarmUp, names: Map<String, String>) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    Panel(onClick = { isExpanded = !isExpanded }) {
        Text(stringResource(R.string.warm_up), style = MaterialTheme.typography.titleMedium)
        Hint(
            pluralStringResource(
                R.plurals.warm_up_summary,
                warmUp.drills.size,
                (warmUp.seconds + 59) / 60,
                warmUp.cardioMinutes,
                warmUp.drills.size,
            ),
        )
        AnimatedVisibility(isExpanded) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                warmUp.drills.forEach { TwoColumns(it.name, it.prescription) }
                warmUp.ramps.groupBy { it.exerciseId }.forEach { (id, steps) ->
                    val loads = steps.map { step ->
                        val load = step.weightKg?.let { stringResource(R.string.kilograms, formatDecimal(it)) } ?: "${step.percent} %"
                        stringResource(R.string.ramp_step, load, step.reps)
                    }
                    Text(stringResource(R.string.ramp_of, names[id].orEmpty()), style = MaterialTheme.typography.bodyMedium)
                    Hint(loads.joinToString(separator = ",  "))
                }
            }
        }
    }
}

@Composable
internal fun TwoColumns(start: String, end: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(start, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Hint(end)
    }
}

@Composable
private fun ExerciseCard(
    item: CoachItem,
    state: WorkoutState,
    substitutes: () -> List<CoachItem>,
    onSwap: (CoachItem) -> Unit,
    onRestore: (() -> Unit)?,
) {
    var isExpanded by rememberSaveable { mutableStateOf(false) }
    var isSwapping by rememberSaveable { mutableStateOf(false) }
    var showsTechnique by rememberSaveable { mutableStateOf(false) }
    val exercise = item.exercise
    val context = state.prepared.context
    Panel(onClick = { isExpanded = !isExpanded }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(exercise.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(LoadText.of(exercise, item.loadKg, context.profile.weightKg), style = MaterialTheme.typography.titleLarge)
        }
        Hint(prescriptionText(item))
        Hint(paceText(item.tempo, item.restSeconds))
        LoadText.plates(exercise, item.loadKg, context.gym.loads)?.let { Hint(it) }
        item.superset?.let { Hint(stringResource(R.string.superset, it), color = IronColors.Chalk) }
        AnimatedVisibility(isExpanded) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint(stringResource(R.string.station_at, item.traits.station.label, stringResource(item.traits.station.zone.label)))
                item.backOffKg?.let { Hint(stringResource(R.string.back_off, LoadText.of(exercise, it, context.profile.weightKg))) }
                item.tempo?.let { Hint(tempoExplained(it)) }
                item.notes.forEach { Hint(it.text, color = IronColors.Chalk) }
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuietButton(stringResource(R.string.busy_station), { isSwapping = true })
                    QuietButton(stringResource(R.string.technique), { showsTechnique = true })
                    if (onRestore != null) QuietButton(stringResource(R.string.restore_exercise), onRestore)
                }
            }
        }
    }
    if (isSwapping) {
        val options = remember(state) { substitutes() }
        SubstituteSheet(exercise, options, context.profile.weightKg, onSwap, { isSwapping = false })
    }
    if (showsTechnique) TechniqueSheet(exercise, { showsTechnique = false }, item.breathing)
}

/** "4 series de 6-8 reps, RIR 2". */
@Composable
internal fun prescriptionText(item: CoachItem): String {
    val amount = amountText(item.target.range, item.exercise.loadType)
    return pluralStringResource(R.plurals.sets_of, item.sets, item.sets, amount) + ", " + stringResource(R.string.rir_value, item.target.rir)
}

/** "Tempo 3-1-1-0, descanso 3:00". */
@Composable
internal fun paceText(tempo: Tempo?, restSeconds: Int): String {
    val rest = formatCountdown(Duration.ofSeconds(restSeconds.toLong()))
    return if (tempo == null) stringResource(R.string.rest_only, rest) else stringResource(R.string.tempo_and_rest, tempo.toString(), rest)
}

@Composable
internal fun tempoExplained(tempo: Tempo): String =
    stringResource(R.string.tempo_explained, tempo.eccentric, tempo.bottom, tempo.concentric, tempo.top)
