package io.github.danix29.irontier.domain.nutrition

import kotlin.math.abs
import kotlin.math.roundToInt

/** What an ingredient is for. Those of the same role are scaled together. */
enum class IngredientRole { PROTEIN, CARBS, FAT, FIXED }

/** @property unitGrams weight of a whole piece that is not split, like an egg. */
data class Ingredient(val foodId: String, val grams: Double, val role: IngredientRole, val unitGrams: Double? = null)

/** One serving. Texts are in Spanish like the rest of the catalog data. */
data class Recipe(
    val id: String,
    val name: String,
    val slots: Set<MealSlot>,
    val minutes: Int,
    val ingredients: List<Ingredient>,
    val steps: List<String>,
)

data class ScaledIngredient(val food: Food, val grams: Double, val unitGrams: Double?)

/** @property fit how close it is to the target, from 0 to 1. */
data class ScaledRecipe(val recipe: Recipe, val ingredients: List<ScaledIngredient>, val nutrients: Nutrients, val fit: Double)

/** Splits the day into meals. Shares are own judgement. */
object MealPlanner {
    private val SHARES = mapOf(
        MealSlot.BREAKFAST to 0.22,
        MealSlot.LUNCH to 0.33,
        MealSlot.SNACK to 0.10,
        MealSlot.POST_WORKOUT to 0.08,
        MealSlot.DINNER to 0.27,
    )

    /** What is left for the day, divided among the meals not logged yet. */
    fun targetFor(slot: MealSlot, remaining: Nutrients, logged: Set<MealSlot>): Nutrients {
        val pending = SHARES.filterKeys { it == slot || it !in logged }.values.sum()
        return remaining * (SHARES.getValue(slot) / pending)
    }

    fun slotAt(hour: Int): MealSlot = when (hour) {
        in 5..11 -> MealSlot.BREAKFAST
        in 12..16 -> MealSlot.LUNCH
        in 17..19 -> MealSlot.SNACK
        else -> MealSlot.DINNER
    }
}

/**
 * Finds the dishes that best cover what is left and how much of each ingredient to use.
 *
 * Tries every combination of the scales of protein, carbohydrates and fat: 13^3 sums per recipe, a few milliseconds
 * for the whole catalog. It is exact and always gives the same answer.
 */
object RecipeRecommender {
    private const val MIN_MEAL_KCAL = 80.0
    private const val GRAMS_STEP = 5.0
    private const val MIN_FIT = 0.35
    private val SCALES = (4..16).map { it / 8.0 }

    fun recommend(
        target: Nutrients,
        slot: MealSlot,
        recipes: List<Recipe>,
        foods: Map<String, Food>,
        limit: Int = 3,
    ): List<ScaledRecipe> {
        if (target.kcal < MIN_MEAL_KCAL) return emptyList()
        return recipes
            .filter { recipe -> slot in recipe.slots && recipe.ingredients.all { it.foodId in foods } }
            .map { scale(it, target, foods) }
            .filter { it.fit >= MIN_FIT }
            .sortedWith(compareByDescending<ScaledRecipe> { it.fit }.thenBy { it.recipe.id })
            .take(limit)
    }

    fun scale(recipe: Recipe, target: Nutrients, foods: Map<String, Food>): ScaledRecipe {
        val byRole = IngredientRole.entries.associateWith { role ->
            total(recipe.ingredients.filter { it.role == role }.map { foods.getValue(it.foodId) to it.grams })
        }
        val fixed = byRole.getValue(IngredientRole.FIXED)
        fun options(role: IngredientRole) = if (byRole.getValue(role) == Nutrients.ZERO) listOf(1.0) else SCALES
        var best = Triple(1.0, 1.0, 1.0)
        var lowest = Double.MAX_VALUE
        for (protein in options(IngredientRole.PROTEIN)) for (carbs in options(IngredientRole.CARBS)) {
            val partial = fixed + byRole.getValue(IngredientRole.PROTEIN) * protein + byRole.getValue(IngredientRole.CARBS) * carbs
            for (fat in options(IngredientRole.FAT)) {
                val error = error(partial + byRole.getValue(IngredientRole.FAT) * fat, target)
                if (error < lowest) {
                    lowest = error
                    best = Triple(protein, carbs, fat)
                }
            }
        }
        val ingredients = recipe.ingredients.map { ingredient ->
            val factor = when (ingredient.role) {
                IngredientRole.PROTEIN -> best.first
                IngredientRole.CARBS -> best.second
                IngredientRole.FAT -> best.third
                IngredientRole.FIXED -> 1.0
            }
            val step = ingredient.unitGrams ?: GRAMS_STEP
            val grams = (ingredient.grams * factor / step).roundToInt().coerceAtLeast(1) * step
            ScaledIngredient(foods.getValue(ingredient.foodId), grams, ingredient.unitGrams)
        }
        val nutrients = total(ingredients.map { it.food to it.grams })
        return ScaledRecipe(recipe, ingredients, nutrients, fit = 1 / (1 + error(nutrients, target)))
    }

    private fun total(items: List<Pair<Food, Double>>): Nutrients =
        items.fold(Nutrients.ZERO) { sum, (food, grams) -> sum + food.nutrients(grams) }

    /** Everything in kcal and relative to the meal. Energy and protein matter the most. */
    private fun error(actual: Nutrients, target: Nutrients): Double {
        val energy = abs(actual.kcal - target.kcal)
        val protein = 4 * abs(actual.protein - target.protein)
        val carbs = 4 * abs(actual.carbs - target.carbs)
        val fat = 9 * abs(actual.fat - target.fat)
        return (1.5 * energy + 1.5 * protein + 0.5 * carbs + 0.5 * fat) / target.kcal
    }
}
