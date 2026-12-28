package io.github.danix29.irontier.domain.nutrition

import java.time.Instant
import java.time.LocalDate

enum class MealSlot { BREAKFAST, LUNCH, SNACK, POST_WORKOUT, DINNER }

/**
 * Something eaten. Keeps its own nutrients, so changing or deleting the food later does not change the past.
 *
 * @property foodId null when it was a whole recipe.
 */
data class FoodEntry(
    val date: LocalDate,
    val slot: MealSlot,
    val name: String,
    val grams: Double,
    val nutrients: Nutrients,
    val loggedAt: Instant,
    val foodId: String? = null,
    val id: Long = NEW_ID,
) {
    init {
        require(name.isNotBlank()) { "name must not be blank" }
        require(grams > 0 && grams <= Food.MAX_GRAMS) { "grams out of range: $grams" }
    }

    companion object {
        const val NEW_ID = 0L

        fun of(food: Food, grams: Double, date: LocalDate, slot: MealSlot, at: Instant) =
            FoodEntry(date, slot, food.name, grams, food.nutrients(grams), at, food.id)
    }
}

data class MealItem(val foodId: String, val grams: Double)

/** A favourite meal, logged with a single tap. */
data class SavedMeal(val name: String, val items: List<MealItem>, val id: Long = FoodEntry.NEW_ID) {
    init {
        require(name.isNotBlank() && name.length <= Food.MAX_NAME_LENGTH) { "invalid name" }
        require(items.isNotEmpty() && items.all { it.grams > 0 && it.grams <= Food.MAX_GRAMS }) { "invalid items" }
    }
}

data class WaterEntry(val date: LocalDate, val milliliters: Int, val loggedAt: Instant, val id: Long = FoodEntry.NEW_ID) {
    init {
        require(milliliters in 1..5000) { "milliliters out of range: $milliliters" }
    }
}

data class DailyIntake(val entries: List<FoodEntry>) {
    val total: Nutrients = sum(entries)

    val loggedSlots: Set<MealSlot> = entries.mapTo(mutableSetOf()) { it.slot }

    fun of(slot: MealSlot): Nutrients = sum(entries.filter { it.slot == slot })

    /** Until the middle of each range of the plan. */
    fun remaining(plan: NutritionPlan): Nutrients = Nutrients(
        kcal = (plan.targetKcal - total.kcal).coerceAtLeast(0.0),
        protein = (plan.protein.middle - total.protein).coerceAtLeast(0.0),
        carbs = (plan.carbs.middle - total.carbs).coerceAtLeast(0.0),
        fat = (plan.fat.middle - total.fat).coerceAtLeast(0.0),
        fiber = 0.0,
    )

    private fun sum(entries: List<FoodEntry>) = entries.fold(Nutrients.ZERO) { sum, entry -> sum + entry.nutrients }

    private val GramRange.middle: Double get() = (min + max) / 2.0
}
