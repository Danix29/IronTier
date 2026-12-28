package io.github.danix29.irontier.web

import androidx.compose.ui.res.pluralStringResource
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.nutrition.FoodSearch
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.presentation.components.amountText
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.nav.RoutineEditorDestination
import io.github.danix29.irontier.presentation.routines.withMax
import io.github.danix29.irontier.presentation.routines.withMin
import java.time.Duration

internal fun Ui.exercisePicker(graph: Graph, onBack: () -> Unit, onPick: (Exercise) -> Unit) = scope("picker") {
    val exercises = graph.store.exercises.observed(emptyList())
    var query by state("")
    var muscle by state<MuscleGroup?>(null)
    // Ignores case and accents, so "triceps" finds "tríceps".
    val words = FoodSearch.normalize(query).split(' ').filter { it.isNotEmpty() }
    val found = exercises.filter { exercise ->
        val name = FoodSearch.normalize(exercise.name)
        (muscle == null || muscle in exercise.primaryMuscles) && words.all { it in name }
    }
    page(
        t(R.string.pick_exercise),
        onBack,
        actions = {
            choices(MuscleGroup.entries, { it == muscle }, { t(it.label) }, scrolls = true) { muscle = if (muscle == it) null else it }
            textField(query, t(R.string.search_exercise), { query = it }, "search")
        },
    ) {
        found.forEach { exercise ->
            el("button", "line", "type" to "button", "onClick" to { onPick(exercise) }) {
                el("span", "column") {
                    text(exercise.name, "title", "span")
                    text((exercise.primaryMuscles.map { t(it.label) } + t(exercise.equipment.label)).joinToString(), "hint", "span")
                }
            }
        }
        if (found.isEmpty()) hint(t(R.string.search_empty))
    }
}

internal fun Ui.routineEditor(graph: Graph, id: Long) = scope("editor $id") {
    val editor = model { graph.routineEditor(RoutineEditorDestination(id)) }
    val state = editor.state.observed()
    var isPicking by state(false)
    var expanded by state<Int?>(null)
    var isLeaving by state(false)
    if (state == null) return@scope loading()
    if (isPicking) {
        return@scope exercisePicker(graph, { isPicking = false }) {
            editor.add(it)
            isPicking = false
        }
    }
    val form = state.form
    page(
        t(if (form.id == Routine.NEW_ID) R.string.routine_new else R.string.routine_edit),
        { if (state.hasChanges) isLeaving = true else Navigator.back() },
        actions = {
            quietButton(t(R.string.add_exercise)) { isPicking = true }
            mainButton(t(R.string.save), form.isValid) { editor.save(Navigator::back) }
        },
    ) {
        textField(form.name, t(R.string.name), { editor.change(form.copy(name = it)) }) { it.length <= Routine.MAX_NAME_LENGTH }
        if (form.exercises.isEmpty()) hint(t(R.string.routine_editor_empty))
        form.exercises.forEachIndexed { index, item ->
            val move = { step: Int ->
                if (index + step in form.exercises.indices) {
                    editor.change(form.move(index, index + step))
                    expanded = index + step
                }
            }
            val remove = {
                editor.change(form.remove(index))
                expanded = null
            }
            val toggle = { expanded = if (expanded == index) null else index }
            plannedExercise(item, state.catalog[item.exerciseId], expanded == index, toggle, { editor.change(form.replace(index, it)) }, move, remove)
        }
    }
    if (isLeaving) {
        confirmDialog(t(R.string.unsaved_title), t(R.string.unsaved_text), t(R.string.unsaved_leave), true, { isLeaving = false }, Navigator::back)
    }
}

private fun Ui.plannedExercise(
    item: RoutineExercise,
    exercise: Exercise?,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onChange: (RoutineExercise) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) = panel(onToggle, isExpanded) {
    val loadType = exercise?.loadType ?: LoadType.EXTERNAL
    val step = if (loadType == LoadType.DURATION) 5 else 1
    val target = item.target
    val rest = formatCountdown(Duration.ofSeconds(item.restSeconds.toLong()))
    fun rir(value: Int) = onChange(item.copy(target = target.copy(rir = value.coerceIn(0..5))))
    fun sets(value: Int) = onChange(item.copy(sets = value.coerceIn(RoutineExercise.SETS_RANGE)))
    fun rest(value: Int) = onChange(item.copy(restSeconds = value.coerceIn(RoutineExercise.REST_RANGE_SECONDS)))

    text(exercise?.name ?: item.exerciseId, "title", "h2")
    val amount = pluralStringResource(R.plurals.sets_of, item.sets, item.sets, amountText(target.range, loadType))
    hint("$amount, ${t(R.string.rir_value, target.rir)}, ${t(R.string.rest_value, rest)}")
    if (!isExpanded) return@panel
    row("halves") {
        stepper(t(R.string.sets), "${item.sets}", { sets(item.sets - 1) }, { sets(item.sets + 1) })
        stepper(t(R.string.rir), "${target.rir}", { rir(target.rir - 1) }, { rir(target.rir + 1) })
    }
    row("halves") {
        stepper(
            t(if (step == 1) R.string.reps_min else R.string.seconds_min), "${target.range.first}",
            { onChange(item.copy(target = target.withMin(target.range.first - step))) }, { onChange(item.copy(target = target.withMin(target.range.first + step))) },
        )
        stepper(
            t(if (step == 1) R.string.reps_max else R.string.seconds_max), "${target.range.last}",
            { onChange(item.copy(target = target.withMax(target.range.last - step))) }, { onChange(item.copy(target = target.withMax(target.range.last + step))) },
        )
    }
    stepper(t(R.string.rest), rest, { rest(item.restSeconds - 15) }, { rest(item.restSeconds + 15) })
    row {
        iconButton(Icon.UP, t(R.string.move_up)) { onMove(-1) }
        iconButton(Icon.DOWN, t(R.string.move_down)) { onMove(1) }
        el("span", "grow")
        quietButton(t(R.string.remove), isDestructive = true, onClick = onRemove)
    }
}
