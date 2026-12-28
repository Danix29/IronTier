package io.github.danix29.irontier.domain.nutrition

import kotlin.math.abs
import kotlin.math.roundToInt

/** What an ingredient is for. Those of the same role are scaled together. */
enum class IngredientRole { PROTEIN, CARBS, FAT, FIXED }

/** @property unitGrams weight of a whole piece that is not split, like an egg. */
data class Ingredient(val foodId: String, val grams: Double, val role: IngredientRole, val unitGrams: Double? = null) {
    init {
        require(grams.isFinite() && grams > 0) { "grams must be positive, was $grams" }
        require(unitGrams == null || unitGrams.isFinite() && unitGrams > 0) { "unitGrams must be positive, was $unitGrams" }
    }
}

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
 * for the whole catalog. It is exact and always gives the same answer. The scales are compared with the quantities
 * already rounded, so the rest of the dish makes up for the pieces that cannot be split.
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
        if (!target.kcal.isFinite() || target.kcal < MIN_MEAL_KCAL) return emptyList()
        return recipes
            .filter { recipe -> slot in recipe.slots && recipe.ingredients.all { it.foodId in foods } }
            .map { scale(it, target, foods) }
            .filter { it.fit >= MIN_FIT }
            .sortedWith(compareByDescending<ScaledRecipe> { it.fit }.thenBy { it.recipe.id })
            .take(limit)
    }

    fun scale(recipe: Recipe, target: Nutrients, foods: Map<String, Food>): ScaledRecipe {
        require(target.kcal.isFinite() && target.kcal > 0) { "there must be something left to eat, was ${target.kcal}" }
        fun options(role: IngredientRole): List<Pair<Double, Nutrients>> {
            val ingredients = recipe.ingredients.filter { it.role == role }
            val scales = if (ingredients.isEmpty() || role == IngredientRole.FIXED) listOf(1.0) else SCALES
            return scales.map { factor -> factor to total(ingredients.map { foods.getValue(it.foodId) to it.scaled(factor) }) }
        }
        val fixed = options(IngredientRole.FIXED).single().second
        val fats = options(IngredientRole.FAT)
        val carbs = options(IngredientRole.CARBS)
        var best = emptyMap<IngredientRole, Double>()
        var lowest = Double.MAX_VALUE
        for ((protein, fromProtein) in options(IngredientRole.PROTEIN)) for ((carb, fromCarbs) in carbs) {
            val partial = fixed + fromProtein + fromCarbs
            for ((fat, fromFat) in fats) {
                val error = error(partial + fromFat, target)
                if (error < lowest) {
                    lowest = error
                    best = mapOf(IngredientRole.PROTEIN to protein, IngredientRole.CARBS to carb, IngredientRole.FAT to fat)
                }
            }
        }
        val ingredients = recipe.ingredients.map { ingredient ->
            ScaledIngredient(foods.getValue(ingredient.foodId), ingredient.scaled(best[ingredient.role] ?: 1.0), ingredient.unitGrams)
        }
        val nutrients = total(ingredients.map { it.food to it.grams })
        return ScaledRecipe(recipe, ingredients, nutrients, fit = 1 / (1 + error(nutrients, target)))
    }

    /** What can be weighed at home, or whole pieces. */
    private fun Ingredient.scaled(factor: Double): Double {
        val step = unitGrams ?: GRAMS_STEP
        return (grams * factor / step).roundToInt().coerceAtLeast(1) * step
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
