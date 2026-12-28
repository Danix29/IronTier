package io.github.danix29.irontier.presentation.forms

import io.github.danix29.irontier.presentation.nutrition.FoodForm
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FoodFormTest {
    private val bread = FoodForm("Pan de molde", kcal = "245", protein = "9,5", carbs = "41", fat = "3,4", portion = "30")

    private fun FoodForm.food() = toFood("ración") { "custom_1" }

    @Test
    fun `a food is copied from its label`() {
        val food = bread.food()!!
        assertEquals("custom_1", food.id)
        assertEquals(9.5, food.per100g.protein)
        assertEquals(30.0, food.portionGrams)
        assertTrue(food.isCustom)
    }

    @Test
    fun `impossible labels are not accepted`() {
        listOf(
            FoodForm(),
            bread.copy(name = "  "),
            bread.copy(kcal = "901"),
            bread.copy(kcal = ""),
            bread.copy(protein = "101"),
            bread.copy(protein = "60", carbs = "60"),
            bread.copy(portion = "0"),
        ).forEach { assertNull(it.food(), it.toString()) }
        // Labels are rounded: 100,5 g is still fine.
        assertNotNull(bread.copy(protein = "0,5", carbs = "100", fat = "0").food())
    }

    @Test
    fun `editing keeps the food it was`() {
        val food = bread.food()!!
        assertEquals(food, FoodForm.of(food).toFood("ración") { error("it already has an id") })
    }
}
