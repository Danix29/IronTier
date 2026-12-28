package io.github.danix29.irontier.presentation.gym

import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.presentation.MainDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcher::class)
class GymViewModelTest {
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)
    private val viewModel by lazy { GymViewModel(store, store) }
    private val hilados = GymCatalog.BASIC_FIT_HILADOS

    @Test
    fun `a station without units is not in the gym`() {
        val without = hilados.withUnits(Station.RACK, 0)
        assertFalse(without.has(Station.RACK))
        assertEquals(1, without.withUnits(Station.RACK, 1).stations[Station.RACK])
        val last = hilados.copy(stations = mapOf(Station.MATS to 1))
        assertEquals(last, last.withUnits(Station.MATS, 0), "nobody can train in a gym without anything")
        val full = hilados.withUnits(Station.RACK, GymProfile.UNITS_RANGE.last)
        assertEquals(full, full.withUnits(Station.RACK, GymProfile.UNITS_RANGE.last + 1))
    }

    @Test
    fun `a new gym is chosen at once and deleting it goes back to the preloaded one`() {
        viewModel.create("Garaje")
        val mine = store.activeGym.value
        assertEquals("Garaje", mine.name)
        assertFalse(mine.isBuiltIn)

        viewModel.delete(mine)

        assertEquals(hilados.id, store.activeGym.value.id)
        assertTrue(store.gyms.value.none { it.id == mine.id })
    }

    @Test
    fun `only a preloaded gym that was edited can go back to how it came`() {
        val settings = store.coachSettings.value
        assertFalse(GymState(listOf(hilados), hilados, settings).isChanged)
        assertTrue(GymState(listOf(hilados), hilados.withUnits(Station.RACK, 9), settings).isChanged)
        assertFalse(GymState(listOf(hilados), GymProfile.complete("mine", "Garaje"), settings).isChanged)
    }
}
