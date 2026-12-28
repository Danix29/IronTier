package io.github.danix29.irontier.web

import androidx.compose.ui.res.pluralStringResource
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.coach.LoadText
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.session.SessionExercise
import io.github.danix29.irontier.domain.session.SetDraft
import io.github.danix29.irontier.presentation.components.amountText
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.session.SessionState
import io.github.danix29.irontier.presentation.session.SessionViewModel
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Duration
import java.time.Instant
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.launch
import org.w3c.dom.Element

internal fun Ui.sessionScreen(graph: Graph) = scope("session") {
    val session = model { graph.session() }
    val state = session.state.observed()
    val rest = session.rest.observed()
    val substitutes = session.substitutes.observed()
    val remaining = remainingOf(rest, session::now)
    var showsList by state(false)
    var isPicking by state(false)
    var isFinishing by state(false)
    var isDiscarding by state(false)
    var showsTechnique by state(false)
    effect(state) {
        if (state == SessionState.Ended) Navigator.open(Tab.BODY)
        null
    }
    var record by state<PerformedSet?>(null)
    effect(session) {
        val job = uiScope.launch { session.records.collect { record = it } }
        ({ job.cancel() })
    }
    val isResting = remaining != null
    val wasResting = useRef(isResting)
    useLayoutEffect({
        val justEnded = rest != null && session.now().toEpochMilli() - rest.endsAt.toEpochMilli() < 2000
        if (wasResting.current && !isResting && justEnded) Chalk.puffFromButton(REST_CHALK, isRing = true)
        wasResting.current = isResting
        undefined
    }, arrayOf(isResting))
    if (state !is SessionState.Active) return@scope loading()
    if (isPicking) {
        return@scope exercisePicker(graph, { isPicking = false }) {
            session.addExercise(it)
            isPicking = false
        }
    }
    val current = state.current
    page(
        state.workout.session.title.ifEmpty { t(R.string.free_workout) },
        Navigator::back,
        header = { el("button", "plain", "type" to "button", "onClick" to { isFinishing = true }) { +t(R.string.finish) } },
        actions = {
            when {
                rest != null && remaining != null -> restPanel(rest, remaining, session)
                state.isComplete && current?.isComplete == true -> mainButton(t(R.string.finish_session)) { isFinishing = true }
                current != null && state.draft != null -> setInput(current, state.draft, state.workout.bodyWeightKg, session)
                else -> mainButton(t(R.string.add_exercise)) { isPicking = true }
            }
            if (current != null) switcher(state.workout.exercises, current, { session.choose(it) }) { showsList = true }
        },
    ) {
        if (current == null) hint(t(R.string.session_empty)) else exerciseDetail(current, session) { showsTechnique = true }
        if (state.isComplete) coolDownPanel(state.workout.coolDown)
    }
    record?.let { recordStamp(it) { record = null } }

    if (showsList) exerciseList(state, session, { isDiscarding = true }, { isPicking = true }) { showsList = false }
    if (current != null && showsTechnique) techniqueSheet(current.exercise, current.breathing) { showsTechnique = false }
    if (current != null && substitutes != null) {
        substituteSheet(current.exercise, substitutes, state.workout.bodyWeightKg, session::closeSubstitutes, session::substitute)
    }
    if (isFinishing) {
        val minutes = Duration.between(state.workout.session.startedAt, session.now()).toMinutes().toInt()
        val summary = if (state.totalSets == 0) {
            t(R.string.finish_empty)
        } else {
            pluralStringResource(R.plurals.finish_summary, state.totalSets, state.totalSets, minutes)
        }
        confirmDialog(t(R.string.finish_title), summary, t(R.string.finish), onDismiss = { isFinishing = false }) { session.finish() }
    }
    if (isDiscarding) {
        confirmDialog(t(R.string.discard_title), t(R.string.discard_text), t(R.string.discard), true, { isDiscarding = false }) { session.discard() }
    }
}

private fun Ui.exerciseDetail(current: SessionExercise, session: SessionViewModel, onTechnique: () -> Unit) {
    val exercise = current.exercise
    val plan = current.plan
    text(exercise.name, "display", "h2")
    column("tight") {
        val number = (current.done.size + 1).coerceAtMost(maxOf(plan.sets, current.done.size))
        hint(t(R.string.session_target, number, plan.sets, amountText(plan.target.range, exercise.loadType), plan.target.rir))
        hint(paceText(plan.tempo, plan.restSeconds))
        plan.superset?.let { hint(t(R.string.superset, it), IronColors.Chalk) }
    }
    row("wrap") {
        quietButton(t(R.string.busy_station), !current.isComplete) { session.findSubstitutes(current) }
        quietButton(t(R.string.technique), onClick = onTechnique)
    }
    if (current.previous.isNotEmpty()) hint(t(R.string.session_previous, current.previous.joinToString(",  ") { setText(it) }))
    if (current.done.isEmpty() && current.rampSets.isNotEmpty()) {
        panel {
            text(t(R.string.ramp_title), "title small", "h3")
            hint(current.rampSets.joinToString(",  ") { rampText(it.weightKg, it.percent, it.reps) })
        }
    }
    doneSets(current, session)
}

private fun Ui.doneSets(current: SessionExercise, session: SessionViewModel) = scope("sets ${current.position}") {
    val sets = elementRef<Element>()
    val count = current.done.size
    val known = useRef(count)
    useLayoutEffect({
        if (count > known.current.unsafeCast<Int>()) {
            // The new set comes from the button.
            val row = sets.current.lastElementChild
            row.scrollIntoView(js("({ block: 'nearest' })"))
            row.unsafeCast<Element>().play(430, mapOf("translate" to "0 10rem", "scale" to 0.94, "opacity" to 0.2), mapOf("opacity" to 1, "offset" to 0.5))
        }
        known.current = count
        undefined
    }, arrayOf(count))
    el("div", "column sets", "ref" to sets) {
        current.done.forEachIndexed { index, set ->
            row("set") {
                text("${index + 1}", "figure-text muted")
                text(setText(set), "figure-text grow")
                hint(t(R.string.rir_value, set.rir))
                if (index == current.done.lastIndex) iconButton(Icon.UNDO, t(R.string.undo_set)) { session.undo() } else el("span", "gap")
            }
        }
    }
}

private fun Ui.setInput(current: SessionExercise, draft: SetDraft, bodyWeightKg: Double, session: SessionViewModel) = scope("input") {
    var editsWeight by state(false)
    var editsAmount by state(false)
    val exercise = current.exercise
    val isTimed = exercise.loadType == LoadType.DURATION
    val step = if (isTimed) 5 else 1
    val amountLabel = t(if (isTimed) R.string.seconds else R.string.reps)
    val weightLabel = t(if (exercise.loadType == LoadType.EXTERNAL) R.string.weight_kg else R.string.extra_kg)
    row("halves") {
        stepper(
            weightLabel, formatDecimal(draft.weightKg), { session.edit(draft.copy(weightKg = current.lighterThan(draft.weightKg))) },
            { session.edit(draft.copy(weightKg = current.heavierThan(draft.weightKg))) }, { editsWeight = true },
        )
        stepper(
            amountLabel, draft.amount.toString(), { session.edit(draft.copy(amount = (draft.amount - step).coerceAtLeast(1))) },
            { session.edit(draft.copy(amount = draft.amount + step)) }, { editsAmount = true },
        )
    }
    LoadText.howToLoad(exercise, draft.weightKg, bodyWeightKg, current.loads)?.let { text(it, "hint center") }
    row("rir") {
        hint(t(R.string.rir))
        (0..5).forEach { rir -> choice("$rir", draft.rir == rir) { session.edit(draft.copy(rir = rir)) } }
    }
    mainButton(t(R.string.log_set)) {
        // Browsers only let a page make sounds after a touch.
        RestAlert.unlock()
        session.logSet()
        Chalk.puffFromButton(SET_CHALK)
    }
    if (editsWeight) {
        numberDialog(weightLabel, formatDecimal(draft.weightKg), { it in 0.0..PerformedSet.MAX_WEIGHT_KG }, { editsWeight = false }) {
            session.edit(draft.copy(weightKg = it))
        }
    }
    if (editsAmount) {
        numberDialog(amountLabel, "${draft.amount}", { it in 1.0..3600.0 && it % 1.0 == 0.0 }, { editsAmount = false }) {
            session.edit(draft.copy(amount = it.toInt()))
        }
    }
}

private fun Ui.restPanel(rest: RestPeriod, remaining: Duration, session: SessionViewModel) = column("rest") {
    row {
        restRing(remaining, rest.total)
        column("grow") {
            text(t(R.string.resting), "headline")
            row("halves") {
                quietButton(t(R.string.rest_less)) { session.extendRest(-15) }
                quietButton(t(R.string.rest_more)) { session.extendRest(15) }
            }
        }
    }
    mainButton(t(R.string.rest_skip)) { session.skipRest() }
}

private fun Ui.switcher(exercises: List<SessionExercise>, current: SessionExercise, onChoose: (Int) -> Unit, onOpenList: () -> Unit) = row {
    val index = exercises.indexOf(current)
    iconButton(Icon.BACK, t(R.string.previous_exercise), index > 0) { onChoose(exercises[index - 1].position) }
    el("button", "plain grow", "type" to "button", "onClick" to onOpenList) { +t(R.string.exercise_position, index + 1, exercises.size) }
    iconButton(Icon.FORWARD, t(R.string.next_exercise), index < exercises.lastIndex) { onChoose(exercises[index + 1].position) }
}

private fun Ui.exerciseList(state: SessionState.Active, session: SessionViewModel, onDiscard: () -> Unit, onAdd: () -> Unit, onDismiss: () -> Unit) =
    sheet(onDismiss) {
        state.workout.exercises.forEach { item ->
            val name = item.exercise.name
            val choose = {
                onDismiss()
                session.choose(item.position)
            }
            row {
                el("button", if (item.isComplete) "line muted" else "line", "type" to "button", "onClick" to choose) {
                    text(name, "title small grow", "span")
                    text("${item.done.size}/${item.plan.sets}", "figure-text", "span")
                }
                iconButton(Icon.REMOVE, t(R.string.remove_one_set, name), item.plan.sets > maxOf(1, item.done.size)) {
                    session.changeSets(item, item.plan.sets - 1)
                }
                iconButton(Icon.ADD, t(R.string.add_one_set, name)) { session.changeSets(item, item.plan.sets + 1) }
                iconButton(Icon.CLOSE, t(R.string.remove_exercise, name), item.done.isEmpty()) { session.removeExercise(item) }
            }
        }
        row("halves") {
            quietButton(t(R.string.discard_session), isDestructive = true) {
                onDismiss()
                onDiscard()
            }
            quietButton(t(R.string.add_exercise)) {
                onDismiss()
                onAdd()
            }
        }
    }

/** Time left, updated once per second and only while the page is visible. Null when there is no rest. */
private fun remainingOf(rest: RestPeriod?, now: () -> Instant): Duration? {
    var tick by state(0)
    effect(rest) {
        if (rest == null) return@effect null
        var timer = 0
        fun schedule() {
            window.clearTimeout(timer)
            val left = rest.remaining(now()).toMillis()
            tick++
            // Wakes up right when the displayed second changes.
            if (left > 0 && !document.asDynamic().hidden) timer = window.setTimeout({ schedule() }, ((left - 1) % 1000 + 1).toInt())
        }
        val onVisible = { _: dynamic -> schedule() }
        document.addEventListener("visibilitychange", onVisible)
        schedule()
        ({
            window.clearTimeout(timer)
            document.removeEventListener("visibilitychange", onVisible)
        })
    }
    return rest?.remaining(now())?.takeIf { it > Duration.ZERO }
}
