package io.github.danix29.irontier.presentation.nutrition

import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.nutrition.FoodCatalog
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.HydrationPlanner
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.usecase.ObserveNutritionDay
import io.github.danix29.irontier.presentation.MainDispatcher
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcher::class)
class NutritionViewModelTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val today = LocalDate.of(2026, 12, 28)
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)
    private val viewModel by lazy {
        NutritionViewModel(store, store, ObserveNutritionDay(store, store, store, NutritionCalculator(), ZoneOffset.UTC), clock, clock.zone)
    }
    private val screen = CoroutineScope(Dispatchers.Default)

    /** The screen is open during the whole test. */
    @BeforeEach
    fun open() {
        screen.launch { viewModel.state.collect {} }
        waitFor { it.isToday }
    }

    /** Waits, because on its way out the screen still uses the main dispatcher, which is about to be reset. */
    @AfterEach
    fun close() = runBlocking { screen.coroutineContext.job.cancelAndJoin() }

    private fun waitFor(condition: (NutritionState) -> Boolean): NutritionState =
        runBlocking { withTimeout(5_000) { viewModel.state.first { it != null && condition(it) }!! } }

    private fun entry(id: String, slot: MealSlot, date: LocalDate = today) =
        FoodEntry.of(FoodCatalog.byId.getValue(id), 100.0, date, slot, NOW)

    @Test
    fun `each day has its own diary and the future does not exist`() {
        runBlocking { store.log(listOf(entry("rice", MealSlot.LUNCH, today.minusDays(1)))) }
        assertTrue(waitFor { it.isToday }.day!!.intake.entries.isEmpty())

        viewModel.previousDay()
        val yesterday = waitFor { !it.isToday }
        assertEquals(today.minusDays(1), yesterday.date)
        assertEquals(1, yesterday.day!!.intake.entries.size)

        viewModel.nextDay()
        viewModel.nextDay()
        assertEquals(today, waitFor { it.isToday }.date)
    }

    @Test
    fun `drinks go to the day on screen`() {
        viewModel.previousDay()
        waitFor { !it.isToday }
        viewModel.drink(500)
        assertEquals(today.minusDays(1), store.water.value.single().date)
        waitFor { it.day!!.drunkMl == 500 }
        viewModel.undoDrink()
        waitFor { it.day!!.drunkMl == 0 }
    }

    @Test
    fun `the water goal moves by hand within its limits`() {
        val before = waitFor { it.day != null }.day!!.water.totalMl
        viewModel.adjustWater(250)
        waitFor { it.day!!.water.totalMl == before + 250 }
        repeat(50) { viewModel.adjustWater(250) }
        assertEquals(HydrationPlanner.ADJUSTMENT_RANGE_ML.last, store.waterAdjustmentMl.value)
    }

    @Test
    fun `a favourite meal keeps only the foods of that meal`() {
        val recipe = entry("rice", MealSlot.LUNCH).copy(name = "Receta", foodId = null)
        runBlocking { store.log(listOf(entry("rice", MealSlot.LUNCH), recipe, entry("oats", MealSlot.BREAKFAST))) }
        waitFor { it.day!!.intake.entries.size == 3 }

        viewModel.saveMeal("Arroz de siempre", MealSlot.LUNCH)
        val meal = store.meals.value.single()
        assertEquals("Arroz de siempre", meal.name)
        assertEquals(listOf("rice"), meal.items.map { it.foodId })

        // Nothing to keep, nothing saved.
        viewModel.saveMeal("Cena", MealSlot.DINNER)
        assertEquals(1, store.meals.value.size)
    }

    @Test
    fun `an entry can be taken out`() {
        runBlocking { store.log(listOf(entry("rice", MealSlot.LUNCH))) }
        val state = waitFor { it.day!!.intake.entries.isNotEmpty() }
        viewModel.delete(state.day!!.intake.entries.single())
        assertFalse(waitFor { it.day!!.intake.entries.isEmpty() }.day!!.intake.total.kcal > 0)
    }
}
