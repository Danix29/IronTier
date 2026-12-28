package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.gym.GymLoads
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LoadTextTest {
    private fun of(id: String, kg: Double?) = LoadText.of(exercise(id), kg, bodyWeightKg = 80.0)

    private fun exercise(id: String) = ExerciseCatalog.exercises.single { it.id == id }

    @Test
    fun `the load is written the way it is picked up`() {
        assertEquals("82,5 kg", of("bench_press", 82.5))
        assertEquals("2 × 22 kg", of("dumbbell_bench_press", 44.0))
        assertEquals("30 kg", of("dumbbell_row", 30.0))
        assertEquals("+10 kg", of("pull_up", 10.0))
        assertEquals("Ayuda de 20 kg", of("assisted_pull_up", 60.0))
        assertEquals("", of("pull_up", 0.0))
        assertEquals("", of("plank", null))
        assertEquals("Por calibrar", of("bench_press", null))
    }

    @Test
    fun `only loads that are not read directly are explained`() {
        fun how(id: String, kg: Double) = LoadText.howToLoad(exercise(id), kg, bodyWeightKg = 80.0, loads = GymLoads())
        assertEquals("20 por lado", how("bench_press", 60.0))
        assertEquals("2 × 15 kg", how("dumbbell_bench_press", 30.0))
        assertEquals("Ayuda de 30 kg", how("assisted_pull_up", 50.0))
        assertNull(how("leg_press", 100.0))
        assertNull(how("pull_up", 10.0))
        assertNull(how("bench_press", 15.0))
    }

    @Test
    fun `plates are listed for one side of the bar`() {
        assertEquals("25 + 5 + 1,25 por lado", LoadText.plates(exercise("bench_press"), 82.5, GymLoads()))
        assertEquals("Solo la barra", LoadText.plates(exercise("bench_press"), 20.0, GymLoads()))
        assertNull(LoadText.plates(exercise("leg_press"), 100.0, GymLoads()))
        assertNull(LoadText.plates(exercise("bench_press"), null, GymLoads()))
    }
}
