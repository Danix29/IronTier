package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.TODAY
import io.github.danix29.irontier.domain.nutrition.FoodCatalog
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.set
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ObserveNutritionDayTest {
    private val store = InMemoryStore(profile(), EXERCISES.values)
    private fun observe(store: InMemoryStore = this.store) =
        ObserveNutritionDay(store, store, store, NutritionCalculator(), ZoneOffset.UTC)(TODAY)

    @Test
    fun `there is nothing without a valid profile`() = runTest {
        assertNull(observe(InMemoryStore(null, EXERCISES.values)).first())
    }

    @Test
    fun `food takes calories off what is left`() = runTest {
        val before = observe().first()!!
        store.log(listOf(FoodEntry.of(FoodCatalog.byId.getValue("rice"), 100.0, TODAY, MealSlot.LUNCH, NOW)))
        val after = observe().first()!!

        assertEquals(before.remaining.kcal - 355, after.remaining.kcal, 1e-6)
    }

    @Test
    fun `training today raises the water goal and yesterday does not`() = runTest {
        val rest = observe().first()!!.water.totalMl
        store.add(List(5) { set(BENCH, 80.0, 8, rir = 1, at = NOW.minusSeconds(86_400L + it * 600), sessionId = 1) })
        assertEquals(rest, observe().first()!!.water.totalMl)

        store.add(List(5) { set(BENCH, 80.0, 8, rir = 1, at = NOW.minusSeconds(it * 600L), sessionId = 2) })
        assertTrue(observe().first()!!.water.totalMl > rest)
    }

    @Test
    fun `drinks add up and the last one can be undone`() = runTest {
        store.addWater(WaterEntry(TODAY, 500, NOW))
        store.addWater(WaterEntry(TODAY, 250, NOW))
        assertEquals(750, observe().first()!!.drunkMl)
        store.undoWater(TODAY)
        assertEquals(500, observe().first()!!.drunkMl)
    }
}
