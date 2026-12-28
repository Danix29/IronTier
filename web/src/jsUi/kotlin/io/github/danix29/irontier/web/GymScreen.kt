package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.gym.withUnits

/** What the coach knows about where and how the user trains. Every change is saved at once. */
internal fun Ui.gymScreen(graph: Graph) = scope("gym") {
    val model = model { graph.gym() }
    val state = model.state.observed() ?: return@scope loading()
    var isCreating by state(false)
    var isRenaming by state(false)
    var isDeleting by state(false)
    val gym = state.active
    val settings = state.coach
    page(t(R.string.gyms), Navigator::back) {
        sectionTitle(t(R.string.discomfort))
        hint(t(R.string.discomfort_detail))
        choices(Joint.entries, { it in settings.discomfort }, { t(it.label) }) {
            model.save(settings.copy(discomfort = if (it in settings.discomfort) settings.discomfort - it else settings.discomfort + it))
        }
        sectionTitle(t(R.string.session_minutes))
        choices(
            listOf(null, 25, 45, 60, 75, 90),
            { it == settings.sessionMinutes },
            { if (it == null) t(R.string.session_minutes_free) else t(R.string.session_minutes_value, it) },
        ) { model.save(settings.copy(sessionMinutes = it)) }

        sectionTitle(t(R.string.gym_choose))
        choices(state.gyms, { it.id == gym.id }, { it.name }) { model.select(it) }
        quietButton(t(R.string.gym_new)) { isCreating = true }

        sectionTitle(t(R.string.gym_stations))
        hint(t(R.string.gym_stations_detail))
        Station.entries.forEach { station ->
            val units = gym.stations[station] ?: 0
            row {
                text(station.label, if (units == 0) "grow muted" else "grow")
                iconButton(Icon.REMOVE, t(R.string.decrease, station.label), units > 0) { model.save(gym.withUnits(station, units - 1)) }
                text("$units", "figure-text")
                iconButton(Icon.ADD, t(R.string.increase, station.label)) { model.save(gym.withUnits(station, units + 1)) }
            }
        }
        sectionTitle(t(R.string.gym_loads))
        loads(gym.loads) { model.save(gym.copy(loads = it)) }

        if (!gym.isBuiltIn) {
            quietButton(t(R.string.rename)) { isRenaming = true }
            quietButton(t(R.string.gym_delete), isDestructive = true) { isDeleting = true }
        } else if (state.isChanged) {
            quietButton(t(R.string.gym_reset)) { isDeleting = true }
        }
    }
    if (isCreating) textDialog(t(R.string.gym_new), "", GymProfile.MAX_NAME_LENGTH, { isCreating = false }) { model.create(it) }
    if (isRenaming) textDialog(t(R.string.gym_name), gym.name, GymProfile.MAX_NAME_LENGTH, { isRenaming = false }) { model.save(gym.copy(name = it)) }
    if (isDeleting) {
        confirmDialog(
            if (gym.isBuiltIn) t(R.string.gym_reset_title) else t(R.string.gym_delete_title, gym.name),
            t(if (gym.isBuiltIn) R.string.gym_reset_text else R.string.gym_delete_text),
            t(if (gym.isBuiltIn) R.string.gym_reset_confirm else R.string.delete),
            isDestructive = true,
            onDismiss = { isDeleting = false },
        ) { model.delete(gym) }
    }
}

private class LoadField(val label: Int, val values: List<Double>, val of: (GymLoads) -> Double, val change: (GymLoads, Double) -> GymLoads)

private val LOAD_FIELDS = listOf(
    LoadField(R.string.gym_bar, listOf(10.0, 15.0, 20.0, 25.0), { it.barKg }) { loads, value -> loads.copy(barKg = value) },
    LoadField(R.string.gym_dumbbell_max, (10..100 step 2).map { it.toDouble() }, { it.dumbbellMaxKg }) { loads, value -> loads.copy(dumbbellMaxKg = value) },
    LoadField(R.string.gym_dumbbell_step, listOf(1.0, 2.0, 2.5, 5.0), { it.dumbbellStepKg }) { loads, value -> loads.copy(dumbbellStepKg = value) },
    LoadField(R.string.gym_stack_step, listOf(1.25, 2.5, 5.0, 7.5, 10.0), { it.stackStepKg }) { loads, value -> loads.copy(stackStepKg = value) },
)

private val PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5)
private const val MAX_LOAD_KG = 200.0

private fun Ui.loads(loads: GymLoads, onChange: (GymLoads) -> Unit) = scope("loads") {
    var typing by state<LoadField?>(null)
    LOAD_FIELDS.forEach { field ->
        val value = field.of(loads)
        stepper(
            t(field.label), formatDecimal(value), { field.values.lastOrNull { it < value }?.let { onChange(field.change(loads, it)) } },
            { field.values.firstOrNull { it > value }?.let { onChange(field.change(loads, it)) } }, { typing = field },
        )
    }
    hint(t(R.string.gym_plates))
    choices(PLATES, { it in loads.platesKg }, { formatDecimal(it) }) { plate ->
        val plates = if (plate in loads.platesKg) loads.platesKg - plate else (loads.platesKg + plate).sortedDescending()
        if (plates.isNotEmpty()) onChange(loads.copy(platesKg = plates))
    }
    typing?.let { field ->
        val isValid = { value: Double -> value <= MAX_LOAD_KG && runCatching { field.change(loads, value) }.isSuccess }
        numberDialog(t(field.label), formatDecimal(field.of(loads)), isValid, { typing = null }) { onChange(field.change(loads, it)) }
    }
}
