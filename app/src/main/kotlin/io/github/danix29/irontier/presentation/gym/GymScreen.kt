package io.github.danix29.irontier.presentation.gym

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.NumberDialog
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Stepper
import io.github.danix29.irontier.presentation.components.TextDialog
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property isChanged whether a preloaded gym no longer matches the one in the app. */
data class GymState(val gyms: List<GymProfile>, val active: GymProfile, val coach: CoachSettings) {
    val isChanged: Boolean get() = GymCatalog.gyms.any { it.id == active.id && it != active }
}

@HiltViewModel
class GymViewModel @Inject constructor(private val gyms: GymProfileRepository, private val coach: CoachRepository) : ViewModel() {
    val state: StateFlow<GymState?> = combine(gyms.gyms, gyms.activeGym, coach.coachSettings, ::GymState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(gym: GymProfile) {
        viewModelScope.launch { gyms.selectGym(gym.id) }
    }

    fun save(gym: GymProfile) {
        viewModelScope.launch { gyms.saveGym(gym) }
    }

    /** Starts with everything, because removing what is missing is quicker than adding what there is. */
    fun create(name: String) {
        viewModelScope.launch {
            val gym = GymProfile.complete("gym_" + UUID.randomUUID(), name)
            gyms.saveGym(gym)
            gyms.selectGym(gym.id)
        }
    }

    /** A preloaded gym goes back to how it came. */
    fun delete(gym: GymProfile) {
        viewModelScope.launch {
            if (!gym.isBuiltIn) gyms.selectGym(GymCatalog.gyms.first().id)
            gyms.deleteGym(gym.id)
        }
    }

    fun save(settings: CoachSettings) {
        viewModelScope.launch { coach.save(settings) }
    }
}

class GymActions(
    val select: (GymProfile) -> Unit = {},
    val save: (GymProfile) -> Unit = {},
    val create: (String) -> Unit = {},
    val delete: (GymProfile) -> Unit = {},
    val saveCoach: (CoachSettings) -> Unit = {},
)

@Composable
fun GymRoute(onBack: () -> Unit, viewModel: GymViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    GymScreen(
        current,
        GymActions(viewModel::select, viewModel::save, viewModel::create, viewModel::delete, viewModel::save),
        onBack,
    )
}

/** What the coach knows about where and how the user trains. Every change is saved at once. */
@Composable
fun GymScreen(state: GymState, actions: GymActions, onBack: () -> Unit) {
    val gym = state.active
    var isCreating by rememberSaveable { mutableStateOf(false) }
    var isRenaming by rememberSaveable { mutableStateOf(false) }
    var isDeleting by rememberSaveable { mutableStateOf(false) }
    val settings = state.coach

    IronScreen(title = stringResource(R.string.gyms), onBack = onBack) {
        item { SectionTitle(stringResource(R.string.discomfort)) }
        item { Hint(stringResource(R.string.discomfort_detail)) }
        item {
            Choices(
                Joint.entries,
                { it in settings.discomfort },
                { stringResource(it.label) },
                {
                    val joints = if (it in settings.discomfort) settings.discomfort - it else settings.discomfort + it
                    actions.saveCoach(settings.copy(discomfort = joints))
                },
            )
        }
        item { SectionTitle(stringResource(R.string.session_minutes)) }
        item {
            Choices(
                SESSION_MINUTES,
                { it == settings.sessionMinutes },
                { if (it == null) stringResource(R.string.session_minutes_free) else stringResource(R.string.session_minutes_value, it) },
                { actions.saveCoach(settings.copy(sessionMinutes = it)) },
            )
        }

        item { SectionTitle(stringResource(R.string.gym_choose)) }
        item { Choices(state.gyms, { it.id == gym.id }, { it.name }, actions.select) }
        item { QuietButton(stringResource(R.string.gym_new), { isCreating = true }, Modifier.fillMaxWidth()) }

        item { SectionTitle(stringResource(R.string.gym_stations)) }
        item { Hint(stringResource(R.string.gym_stations_detail)) }
        Station.entries.forEach { station ->
            item(key = station.name) {
                UnitsRow(station, gym.stations[station] ?: 0, { actions.save(gym.withUnits(station, it)) })
            }
        }

        item { SectionTitle(stringResource(R.string.gym_loads)) }
        item { LoadsEditor(gym.loads, { actions.save(gym.copy(loads = it)) }) }

        if (!gym.isBuiltIn) {
            item { QuietButton(stringResource(R.string.rename), { isRenaming = true }, Modifier.fillMaxWidth()) }
            item { QuietButton(stringResource(R.string.gym_delete), { isDeleting = true }, Modifier.fillMaxWidth(), color = IronColors.Error) }
        } else if (state.isChanged) {
            item { QuietButton(stringResource(R.string.gym_reset), { isDeleting = true }, Modifier.fillMaxWidth()) }
        }
    }

    if (isCreating) {
        TextDialog(stringResource(R.string.gym_new), "", GymProfile.MAX_NAME_LENGTH, actions.create, { isCreating = false })
    }
    if (isRenaming) {
        TextDialog(stringResource(R.string.gym_name), gym.name, GymProfile.MAX_NAME_LENGTH, { actions.save(gym.copy(name = it)) }, { isRenaming = false })
    }
    if (isDeleting) {
        ConfirmDialog(
            title = if (gym.isBuiltIn) stringResource(R.string.gym_reset_title) else stringResource(R.string.gym_delete_title, gym.name),
            text = stringResource(if (gym.isBuiltIn) R.string.gym_reset_text else R.string.gym_delete_text),
            confirm = stringResource(if (gym.isBuiltIn) R.string.gym_reset_confirm else R.string.delete),
            onConfirm = { actions.delete(gym) },
            onDismiss = { isDeleting = false },
            isDestructive = true,
        )
    }
}

/** Without units the station is not in the gym, and at least one has to be left. */
internal fun GymProfile.withUnits(station: Station, units: Int): GymProfile = when {
    units > GymProfile.UNITS_RANGE.last -> this
    units > 0 -> copy(stations = stations + (station to units))
    else -> copy(stations = stations - station)
}

@Composable
private fun UnitsRow(station: Station, units: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            station.label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (units == 0) IronColors.ChalkMuted else IronColors.Chalk,
        )
        IconAction(IronIcons.Remove, stringResource(R.string.decrease, station.label), { onChange(units - 1) }, enabled = units > 0)
        Text(units.toString(), style = MaterialTheme.typography.titleLarge)
        IconAction(IronIcons.Add, stringResource(R.string.increase, station.label), { onChange(units + 1) })
    }
}

private enum class LoadField(val label: Int, val values: List<Double>) {
    BAR(R.string.gym_bar, listOf(10.0, 15.0, 20.0, 25.0)),
    DUMBBELL_MAX(R.string.gym_dumbbell_max, (10..100 step 2).map { it.toDouble() }),
    DUMBBELL_STEP(R.string.gym_dumbbell_step, listOf(1.0, 2.0, 2.5, 5.0)),
    STACK_STEP(R.string.gym_stack_step, listOf(1.25, 2.5, 5.0, 7.5, 10.0)),
    ;

    fun of(loads: GymLoads): Double = when (this) {
        BAR -> loads.barKg
        DUMBBELL_MAX -> loads.dumbbellMaxKg
        DUMBBELL_STEP -> loads.dumbbellStepKg
        STACK_STEP -> loads.stackStepKg
    }

    fun change(loads: GymLoads, value: Double): GymLoads = when (this) {
        BAR -> loads.copy(barKg = value)
        DUMBBELL_MAX -> loads.copy(dumbbellMaxKg = value)
        DUMBBELL_STEP -> loads.copy(dumbbellStepKg = value)
        STACK_STEP -> loads.copy(stackStepKg = value)
    }
}

@Composable
private fun LoadsEditor(loads: GymLoads, onChange: (GymLoads) -> Unit) {
    var typing by rememberSaveable { mutableStateOf<LoadField?>(null) }
    Column {
        LoadField.entries.forEach { field ->
            val value = field.of(loads)
            Stepper(
                stringResource(field.label),
                formatDecimal(value),
                onMinus = { field.values.lastOrNull { it < value }?.let { onChange(field.change(loads, it)) } },
                onPlus = { field.values.firstOrNull { it > value }?.let { onChange(field.change(loads, it)) } },
                onEdit = { typing = field },
            )
        }
        Hint(stringResource(R.string.gym_plates))
        Choices(
            PLATES,
            { it in loads.platesKg },
            { formatDecimal(it) },
            { plate ->
                val plates = if (plate in loads.platesKg) loads.platesKg - plate else (loads.platesKg + plate).sortedDescending()
                if (plates.isNotEmpty()) onChange(loads.copy(platesKg = plates))
            },
        )
    }
    typing?.let { field ->
        NumberDialog(
            stringResource(field.label),
            formatDecimal(field.of(loads)),
            isValid = { runCatching { field.change(loads, it) }.isSuccess && it <= MAX_LOAD_KG },
            onConfirm = { onChange(field.change(loads, it)) },
            onDismiss = { typing = null },
        )
    }
}

private val SESSION_MINUTES = listOf(null, 25, 45, 60, 75, 90)
private val PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5)
private const val MAX_LOAD_KG = 200.0
