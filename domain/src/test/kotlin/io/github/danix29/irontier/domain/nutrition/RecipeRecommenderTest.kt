package io.github.danix29.irontier.domain.nutrition

import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class RecipeRecommenderTest {
    private val foods = FoodCatalog.byId
    private fun recommend(target: Nutrients, slot: MealSlot = MealSlot.LUNCH) =
        RecipeRecommender.recommend(target, slot, RecipeCatalog.recipes, foods)
    private val lunch = Nutrients(kcal = 800.0, protein = 50.0, carbs = 90.0, fat = 25.0, fiber = 0.0)

    @Test
    fun `every recipe is complete and uses known foods`() {
        assertTrue(RecipeCatalog.recipes.size >= 30)
        assertEquals(RecipeCatalog.recipes.size, RecipeCatalog.recipes.map { it.id }.toSet().size)
        for (recipe in RecipeCatalog.recipes) {
            assertTrue(recipe.ingredients.all { it.foodId in foods }, "${recipe.id}: ${recipe.ingredients.map { it.foodId } - foods.keys}")
            assertTrue(recipe.steps.size >= 2 && recipe.minutes in 1..60 && recipe.slots.isNotEmpty(), recipe.id)
        }
        MealSlot.entries.forEach { slot -> assertTrue(RecipeCatalog.recipes.count { slot in it.slots } >= 5, "$slot") }
    }

    @Test
    fun `the best dishes come first and fit what is left`() {
        val best = recommend(lunch)
        assertEquals(3, best.size)
        assertEquals(best.sortedByDescending { it.fit }, best)
        assertEquals(800.0, best.first().nutrients.kcal, 80.0)
        assertEquals(50.0, best.first().nutrients.protein, 10.0)
        assertTrue(best.all { MealSlot.LUNCH in it.recipe.slots })
    }

    @Test
    fun `quantities grow with the need of each macronutrient`() {
        val recipe = RecipeCatalog.recipes.first { it.id == "chicken_rice" }
        fun grams(target: Nutrients, id: String) =
            RecipeRecommender.scale(recipe, target, foods).ingredients.single { it.food.id == id }.grams
        val moreCarbs = lunch.copy(kcal = 1100.0, carbs = 165.0)
        assertTrue(grams(moreCarbs, "rice") > grams(lunch, "rice"))
        val moreProtein = lunch.copy(kcal = 900.0, protein = 75.0)
        assertTrue(grams(moreProtein, "chicken_breast") > grams(lunch, "chicken_breast"))
    }

    @Test
    fun `quantities can be weighed at home`() {
        for (recipe in RecipeCatalog.recipes) for (kcal in listOf(300.0, 700.0, 1200.0)) {
            val scaled = RecipeRecommender.scale(recipe, lunch * (kcal / 800), foods)
            for (item in scaled.ingredients) {
                val unit = item.unitGrams
                assertTrue(if (unit == null) item.grams % 5 == 0.0 else item.grams % unit == 0.0, "${recipe.id} ${item.food.id} ${item.grams}")
                assertTrue(item.grams > 0)
            }
        }
    }

    @Test
    fun `whole pieces are made up for with the rest of the dish`() {
        val scales = (4..16).map { it / 8.0 }
        for (recipe in RecipeCatalog.recipes) for (kcal in listOf(300.0, 700.0)) {
            val target = lunch * (kcal / 800)
            fun nutrients(role: IngredientRole, factor: Double) = recipe.ingredients.filter { it.role == role }.fold(Nutrients.ZERO) { sum, item ->
                val step = item.unitGrams ?: 5.0
                sum + foods.getValue(item.foodId).nutrients((item.grams * factor / step).roundToInt().coerceAtLeast(1) * step)
            }
            val (proteins, carbs, fats) = listOf(IngredientRole.PROTEIN, IngredientRole.CARBS, IngredientRole.FAT).map { role -> scales.map { nutrients(role, it) } }
            val fixed = nutrients(IngredientRole.FIXED, 1.0)
            val best = proteins.maxOf { protein -> carbs.maxOf { carb -> fats.maxOf { fat -> fit(fixed + protein + carb + fat, target) } } }
            assertEquals(best, RecipeRecommender.scale(recipe, target, foods).fit, 1e-9, "${recipe.id} $kcal")
        }
    }

    private fun fit(actual: Nutrients, target: Nutrients): Double {
        val main = abs(actual.kcal - target.kcal) + 4 * abs(actual.protein - target.protein)
        val rest = 4 * abs(actual.carbs - target.carbs) + 9 * abs(actual.fat - target.fat)
        return 1 / (1 + (1.5 * main + 0.5 * rest) / target.kcal)
    }

    @Test
    fun `an impossible target is refused instead of giving absurd portions`() {
        for (kcal in listOf(0.0, -100.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertTrue(recommend(lunch.copy(kcal = kcal)).isEmpty(), "$kcal")
            assertThrows<IllegalArgumentException> { RecipeRecommender.scale(RecipeCatalog.recipes.first(), lunch.copy(kcal = kcal), foods) }
        }
        assertThrows<IllegalArgumentException> { Ingredient("egg", 60.0, IngredientRole.PROTEIN, unitGrams = 0.0) }
        assertThrows<IllegalArgumentException> { Ingredient("egg", -1.0, IngredientRole.PROTEIN) }
    }

    @Test
    fun `the nutrients shown are those of the scaled quantities`() {
        val scaled = recommend(lunch).first()
        val expected = scaled.ingredients.fold(Nutrients.ZERO) { sum, item -> sum + item.food.nutrients(item.grams) }
        assertEquals(expected.kcal, scaled.nutrients.kcal, 1e-6)
    }

    @Test
    fun `with nothing left there is nothing to recommend`() {
        assertTrue(recommend(Nutrients.ZERO).isEmpty())
        assertTrue(recommend(lunch.copy(kcal = 60.0)).isEmpty())
    }

    @Test
    fun `the same day always gets the same answer`() {
        assertEquals(recommend(lunch), recommend(lunch))
    }

    @Test
    fun `each meal gets its share of what is left`() {
        val left = Nutrients(2000.0, 150.0, 200.0, 60.0, 0.0)
        val all = MealPlanner.targetFor(MealSlot.LUNCH, left, logged = emptySet())
        val late = MealPlanner.targetFor(MealSlot.DINNER, left, logged = setOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.SNACK, MealSlot.POST_WORKOUT))
        assertTrue(all.kcal in 500.0..900.0, "${all.kcal}")
        assertEquals(2000.0, late.kcal, 1e-9)
    }

    @Test
    fun `the slot follows the time of day`() {
        assertEquals(
            listOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.SNACK, MealSlot.DINNER),
            listOf(8, 14, 18, 21).map { MealPlanner.slotAt(it) },
        )
    }
}
