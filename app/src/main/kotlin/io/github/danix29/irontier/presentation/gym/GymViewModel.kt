package io.github.danix29.irontier.presentation.gym

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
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

/** Without units the station is not in the gym, and at least one has to be left. */
internal fun GymProfile.withUnits(station: Station, units: Int): GymProfile = when {
    units > GymProfile.UNITS_RANGE.last || units <= 0 && stations.keys == setOf(station) -> this
    units > 0 -> copy(stations = stations + (station to units))
    else -> copy(stations = stations - station)
}
