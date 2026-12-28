package io.github.danix29.irontier.domain.nutrition

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.TODAY
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FoodDiaryTest {
    private val rice = FoodCatalog.byId.getValue("rice")
    private fun entry(grams: Double, slot: MealSlot = MealSlot.LUNCH) = FoodEntry.of(rice, grams, TODAY, slot, NOW)

    @Test
    fun `an entry keeps what the food was worth when it was logged`() {
        val entry = entry(50.0)
        assertEquals(rice.per100g * 0.5, entry.nutrients)
        assertEquals(rice.name, entry.name)
    }

    @Test
    fun `the day adds up by meal and in total`() {
        val day = DailyIntake(listOf(entry(50.0), entry(100.0), entry(100.0, MealSlot.DINNER)))
        assertEquals(rice.per100g.kcal * 2.5, day.total.kcal, 1e-9)
        assertEquals(rice.per100g.kcal * 1.5, day.of(MealSlot.LUNCH).kcal, 1e-9)
        assertEquals(setOf(MealSlot.LUNCH, MealSlot.DINNER), day.loggedSlots)
    }

    @Test
    fun `what is left never goes below zero`() {
        val plan = NutritionPlan(1700, 2500, 2500, GramRange(140, 180), GramRange(60, 80), GramRange(250, 350), null)
        val left = DailyIntake(listOf(entry(100.0))).remaining(plan)
        assertEquals(2500 - rice.per100g.kcal, left.kcal, 1e-9)
        assertEquals(160 - rice.per100g.protein, left.protein, 1e-9)
        assertEquals(0.0, DailyIntake(List(20) { entry(100.0) }).remaining(plan).kcal)
    }

    @Test
    fun `amounts have sensible limits`() {
        assertThrows(IllegalArgumentException::class.java) { entry(0.0) }
        assertThrows(IllegalArgumentException::class.java) { entry(5001.0) }
        assertThrows(IllegalArgumentException::class.java) { SavedMeal(" ", listOf(MealItem("rice", 10.0))) }
        assertThrows(IllegalArgumentException::class.java) { SavedMeal("Comida", emptyList()) }
    }
}
