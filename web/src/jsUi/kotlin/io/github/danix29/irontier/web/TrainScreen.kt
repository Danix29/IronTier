package io.github.danix29.irontier.web

import androidx.compose.ui.res.pluralStringResource
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.catalog.TechniqueCatalog
import io.github.danix29.irontier.domain.coach.Breathing
import io.github.danix29.irontier.domain.coach.CoachItem
import io.github.danix29.irontier.domain.coach.CoachedWarmUp
import io.github.danix29.irontier.domain.coach.LoadText
import io.github.danix29.irontier.domain.coach.Readiness
import io.github.danix29.irontier.domain.coach.SessionTime
import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.TimeAdvice
import io.github.danix29.irontier.domain.gym.TimeVerdict
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import io.github.danix29.irontier.presentation.components.amountText
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import io.github.danix29.irontier.presentation.train.TrainState
import io.github.danix29.irontier.presentation.train.TrainViewModel
import io.github.danix29.irontier.presentation.workout.WorkoutState
import io.github.danix29.irontier.presentation.workout.WorkoutViewModel
import java.time.Duration
import kotlinx.coroutines.launch

/** Without check-ins, which need the app: a session in progress is reopened, never replaced. */
private fun start(graph: Graph, title: String, exercises: List<RoutineExercise>) {
    uiScope.launch {
        graph.store.startSession(graph.clock.instant(), null, Workout(title, exercises))
        Navigator.open(Screen.Session)
    }
}

internal fun Ui.trainScreen(graph: Graph, train: TrainViewModel, workout: WorkoutViewModel) = scope("train") {
    val state = train.state.observed() ?: return@scope loading()
    var showsRoutines by keptState("routines", false)
    val tabs: Ui.() -> Unit = {
        segmented(listOf(false, true), showsRoutines, { t(if (it) R.string.tab_routines else R.string.tab_plan) }) { showsRoutines = it }
    }
    if (showsRoutines) routinesTab(graph, state, train, tabs) else planTab(graph, state, train, workout, tabs)
}

private fun Ui.planTab(graph: Graph, state: TrainState, train: TrainViewModel, workout: WorkoutViewModel, tabs: Ui.() -> Unit) = scope("plan") {
    var chosen by keptState<Int?>("day", null)
    val index = chosen?.takeIf { it in state.plan.days.indices } ?: state.suggestedDay
    var saved by state<Int?>(null)
    effect(index) {
        workout.open(WorkoutSource.PlanDay(index))
        null
    }
    val name = t(state.plan.days[index].focus.label)
    // The previous day stays out of the way while this one is being prepared.
    val ready = workout.state.observed()?.takeIf { it.source == WorkoutSource.PlanDay(index) }
    val exercises = ready?.prepared?.day?.toRoutineExercises().orEmpty()
    page(
        if (index == state.suggestedDay) t(R.string.plan_today, name) else name,
        actions = {
            choices(state.plan.days.indices.toList(), { it == index }, { t(R.string.plan_day, it + 1, t(state.plan.days[it].focus.label)) }, scrolls = true) {
                chosen = it
            }
            tabs()
            mainButton(t(R.string.start_workout, name), exercises.isNotEmpty()) { start(graph, name, exercises) }
        },
    ) {
        if (ready == null) return@page loading()
        if (exercises.isEmpty()) return@page hint(t(R.string.plan_no_exercises))
        workoutDetail(graph, ready, workout)
        if (state.plan.belowMinimum.isNotEmpty()) {
            hint(t(R.string.plan_below_minimum, state.plan.belowMinimum.joinToString { t(it.label).lowercase() }))
        }
        quietButton(t(if (saved == index) R.string.plan_copied else R.string.plan_copy), saved != index) {
            // The weight is worked out again every day.
            train.save(Routine(t(R.string.plan_copy_name, name), exercises.map { it.copy(weightKg = null) }))
            saved = index
        }
    }
}

private fun Ui.routinesTab(graph: Graph, state: TrainState, train: TrainViewModel, tabs: Ui.() -> Unit) = scope("routines") {
    var selectedId by state<Long?>(null)
    var toDelete by state<Routine?>(null)
    val selected = state.routines.firstOrNull { it.id == selectedId }
    page(
        t(R.string.tab_routines),
        header = { iconButton(Icon.ADD, t(R.string.routine_new)) { Navigator.open(Screen.RoutineEditor(Routine.NEW_ID)) } },
        actions = {
            tabs()
            if (selected == null) {
                mainButton(t(R.string.free_workout)) { start(graph, t(R.string.free_workout), emptyList()) }
            } else {
                mainButton(t(R.string.prepare_workout, selected.name)) { Navigator.open(Screen.SavedRoutine(selected.id)) }
            }
        },
    ) {
        if (state.routines.isEmpty()) {
            hint(t(R.string.routines_empty))
            quietButton(t(R.string.routine_new)) { Navigator.open(Screen.RoutineEditor(Routine.NEW_ID)) }
        }
        state.routines.forEach { routine ->
            val isSelected = routine.id == selectedId
            panel({ selectedId = if (isSelected) null else routine.id }, isSelected, isSelected) {
                text(routine.name, "figure-text", "h2")
                hint(routine.exercises.mapNotNull { state.exercises[it.exerciseId]?.name }.joinToString().ifEmpty { t(R.string.routine_empty) })
                if (isSelected) {
                    row("wrap") {
                        quietButton(t(R.string.edit)) { Navigator.open(Screen.RoutineEditor(routine.id)) }
                        quietButton(t(R.string.duplicate)) {
                            train.save(routine.duplicate(t(R.string.routine_copy_name, routine.name).take(Routine.MAX_NAME_LENGTH)))
                        }
                        quietButton(t(R.string.delete), isDestructive = true) { toDelete = routine }
                    }
                }
            }
        }
    }
    toDelete?.let { routine ->
        confirmDialog(t(R.string.routine_delete_title, routine.name), t(R.string.routine_delete_text), t(R.string.delete), true, { toDelete = null }) {
            train.delete(routine)
        }
    }
}

internal fun Ui.savedRoutineScreen(graph: Graph, id: Long) = scope("saved $id") {
    val workout = model(id) { graph.workout().apply { open(WorkoutSource.Saved(id)) } }
    val state = workout.state.observed() ?: return@scope loading()
    val title = state.prepared.title.orEmpty()
    val day = state.prepared.day
    page(title, Navigator::back, actions = { mainButton(t(R.string.start), day.items.isNotEmpty()) { start(graph, title, day.toRoutineExercises()) } }) {
        workoutDetail(graph, state, workout)
    }
}

/** The whole session before starting it: when to go, how long it takes and exactly what to do. */
private fun Ui.workoutDetail(graph: Graph, state: WorkoutState, workout: WorkoutViewModel) {
    val prepared = state.prepared
    val day = prepared.day
    crowdPanel(graph, prepared.context.gym, state.timing, state.today.isPeakMode, workout::setPeakMode)
    timePanel(day.time)
    hint(t(R.string.readiness_question))
    segmented(Readiness.entries, state.today.readiness, { t(it.label) }, { workout.setReadiness(it) })
    // A routine written by the user is done as it is.
    if (state.source is WorkoutSource.PlanDay) {
        toggle(t(R.string.short_session), t(R.string.short_session_detail), state.today.isShort, workout::setShort)
    }
    if (day.advice.isNotEmpty()) hint(day.advice.joinToString(" ") { it.text })
    warmUpPanel(day.warmUp, day.items.associate { it.exercise.id to it.exercise.name })
    day.items.forEachIndexed { position, item ->
        exercisePanel(
            item, state, { prepared.substitutes(position) }, { workout.swap(item, it) },
            if (item.exercise.id in state.swapped) ({ workout.restore(item) }) else null,
        )
    }
    if (day.warmUp.coolDown.isNotEmpty()) coolDownPanel(day.warmUp.coolDown)
}

internal fun Ui.coolDownPanel(stretches: List<String>) = panel {
    text(t(R.string.cool_down), "title", "h2")
    stretches.forEach { hint(it) }
}

private fun Ui.crowdPanel(graph: Graph, gym: GymProfile, advice: TimeAdvice, isPeakMode: Boolean, onPeakMode: (Boolean) -> Unit) = scope("crowd") {
    var reported by state<OccupancyLevel?>(null)
    panel {
        text(t(R.string.crowd_question), "title small", "h2")
        val now = advice.now
        if (now != null) {
            el("p", "display", "style" to "color:${now.verdict.color.css}") { +t(now.verdict.label) }
            val queues = when (now.verdict) {
                TimeVerdict.OPTIMAL -> R.string.crowd_optimal
                TimeVerdict.MODERATE -> R.string.crowd_moderate
                TimeVerdict.SATURATED -> R.string.crowd_saturated
            }
            hint(t(queues, now.occupancy, gym.name))
        } else {
            val text = when {
                gym.crowd.isEmpty() -> R.string.crowd_unknown
                advice.hours.isEmpty() -> R.string.crowd_closed
                else -> R.string.crowd_not_open
            }
            hint(t(text, gym.name))
        }
        if (advice.hours.size > 1) {
            el("div", "hours", "aria-hidden" to "true") {
                advice.hours.forEach { el("div", null, "style" to "height:${maxOf(it.occupancy, 6)}%;background:${it.verdict.color.css}") }
            }
            row("between small") {
                text("${advice.hours.first().hour}:00", tag = "span")
                text("${advice.hours.last().hour + 1}:00", tag = "span")
            }
        }
        if (advice.best.isNotEmpty()) text(t(R.string.crowd_best, advice.best.joinToString { "${it.hour}:00" }))
        advice.bottleneck?.let { hint(t(R.string.crowd_bottleneck, it.label)) }
        if (now != null) {
            hint(t(R.string.crowd_ask))
            // Once per visit: a second answer would count twice.
            segmented(OccupancyLevel.entries, reported, { it?.let { level -> t(level.label) }.orEmpty() }) { level ->
                if (level == null || reported != null) return@segmented
                reported = level
                val at = graph.clock.instant()
                val local = at.atZone(graph.zone)
                uiScope.launch { graph.store.addReport(OccupancyReport(gym.id, local.dayOfWeek, local.hour, level, at)) }
            }
        }
        toggle(t(R.string.peak_mode), t(R.string.peak_mode_detail), isPeakMode, onPeakMode)
    }
}

private fun Ui.timePanel(time: SessionTime) = panel {
    val parts = listOf(
        time.warmUpSeconds to IronColors.ChalkMuted,
        time.workSeconds to IronColors.Chalk,
        time.restSeconds to IronColors.Untrained,
        time.setupSeconds to IronColors.Edge,
    )
    val minutes = parts.map { (it.first + 30) / 60 }
    text(t(R.string.time_total, time.totalMinutes), "headline", "h2")
    el("div", "parts", "aria-hidden" to "true") {
        parts.filter { it.first > 0 }.forEach { (seconds, color) -> el("div", null, "style" to "flex:$seconds;background:${color.css}") }
    }
    hint(t(R.string.time_parts, minutes[0], minutes[1], minutes[2], minutes[3]))
}

private fun Ui.warmUpPanel(warmUp: CoachedWarmUp, names: Map<String, String>) = scope("warm up") {
    var isExpanded by state(false)
    panel({ isExpanded = !isExpanded }, isExpanded) {
        text(t(R.string.warm_up), "title", "h2")
        val drills = warmUp.drills.size
        hint(pluralStringResource(R.plurals.warm_up_summary, drills, (warmUp.seconds + 59) / 60, warmUp.cardioMinutes, drills))
        if (!isExpanded) return@panel
        warmUp.drills.forEach { twoColumns(it.name, it.prescription) }
        warmUp.ramps.groupBy { it.exerciseId }.forEach { (id, steps) ->
            text(t(R.string.ramp_of, names[id].orEmpty()))
            hint(steps.joinToString(",  ") { rampText(it.weightKg, it.percent, it.reps) })
        }
    }
}

internal fun rampText(weightKg: Double?, percent: Int, reps: Int): String =
    t(R.string.ramp_step, weightKg?.let { t(R.string.kilograms, formatDecimal(it)) } ?: "$percent %", reps)

internal fun Ui.twoColumns(start: String, end: String) = row("top") {
    text(start, "grow")
    hint(end)
}

private fun Ui.exercisePanel(item: CoachItem, state: WorkoutState, substitutes: () -> List<CoachItem>, onSwap: (CoachItem) -> Unit, onRestore: (() -> Unit)?) =
    scope(item.exercise.id) {
        var isExpanded by state(false)
        var options by state<List<CoachItem>?>(null)
        var showsTechnique by state(false)
        val exercise = item.exercise
        val context = state.prepared.context
        panel({ isExpanded = !isExpanded }, isExpanded) {
            row("top") {
                text(exercise.name, "title grow", "h2")
                text(LoadText.of(exercise, item.loadKg, context.profile.weightKg), "figure-text")
            }
            hint(prescriptionText(item))
            hint(paceText(item.tempo, item.restSeconds))
            LoadText.plates(exercise, item.loadKg, context.gym.loads)?.let { hint(it) }
            item.superset?.let { hint(t(R.string.superset, it), IronColors.Chalk) }
            if (!isExpanded) return@panel
            hint(t(R.string.station_at, item.traits.station.label, t(item.traits.station.zone.label)))
            item.backOffKg?.let { hint(t(R.string.back_off, LoadText.of(exercise, it, context.profile.weightKg))) }
            item.tempo?.let { hint(t(R.string.tempo_explained, it.eccentric, it.bottom, it.concentric, it.top)) }
            item.notes.forEach { hint(it.text, IronColors.Chalk) }
            row("wrap") {
                quietButton(t(R.string.busy_station)) { options = substitutes() }
                quietButton(t(R.string.technique)) { showsTechnique = true }
                if (onRestore != null) quietButton(t(R.string.restore_exercise), onClick = onRestore)
            }
        }
        options?.let { substituteSheet(exercise, it, context.profile.weightKg, { options = null }, onSwap) }
        if (showsTechnique) techniqueSheet(exercise, item.breathing) { showsTechnique = false }
    }

/** "4 series de 6-8 reps, RIR 2". */
private fun prescriptionText(item: CoachItem): String =
    pluralStringResource(R.plurals.sets_of, item.sets, item.sets, amountText(item.target.range, item.exercise.loadType)) + ", " +
        t(R.string.rir_value, item.target.rir)

/** "Tempo 3-1-1-0, descanso 3:00". */
internal fun paceText(tempo: Tempo?, restSeconds: Int): String {
    val rest = formatCountdown(Duration.ofSeconds(restSeconds.toLong()))
    return if (tempo == null) t(R.string.rest_only, rest) else t(R.string.tempo_and_rest, tempo.toString(), rest)
}

/** Equivalents for a busy station, with the load each one needs. */
internal fun Ui.substituteSheet(exercise: Exercise, options: List<CoachItem>, bodyWeightKg: Double, onDismiss: () -> Unit, onPick: (CoachItem) -> Unit) =
    sheet(onDismiss) {
        text(t(R.string.substitutes), "headline", "h2")
        hint(t(if (options.isEmpty()) R.string.substitutes_empty else R.string.substitutes_detail, exercise.name))
        options.forEach { option ->
            val pick = {
                onDismiss()
                onPick(option)
            }
            el("button", "line", "type" to "button", "onClick" to pick) {
                el("span", "column grow") {
                    text(option.exercise.name, "title", "span")
                    text(option.traits.station.label, "hint", "span")
                }
                text(LoadText.of(option.exercise, option.loadKg, bodyWeightKg), "figure-text", "span")
            }
        }
    }

internal fun Ui.techniqueSheet(
    exercise: Exercise,
    breathing: Breathing = Breathing.usual(exercise),
    onDismiss: () -> Unit,
) = sheet(onDismiss) {
    val technique = TechniqueCatalog.of(exercise)
    text(exercise.name, "headline", "h2")
    if (!technique.isSpecific) hint(t(R.string.technique_similar))
    val parts = listOf(
        R.string.technique_setup to listOf(technique.setup),
        R.string.technique_execution to technique.execution.mapIndexed { index, step -> "${index + 1}. $step" },
        R.string.technique_breathing to listOf(t(breathing.label)),
        R.string.technique_mistakes to technique.mistakes,
        R.string.technique_internal to listOf(technique.internalCue),
        R.string.technique_external to listOf(technique.externalCue),
        R.string.technique_safety to listOf(technique.safety),
    )
    parts.forEach { (title, lines) ->
        sectionTitle(t(title))
        lines.forEach { text(it) }
    }
}
