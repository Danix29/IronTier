package io.github.danix29.irontier.domain.nutrition

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FoodCatalogTest {
    private val foods = FoodCatalog.foods

    @Test
    fun `there is a useful number of foods without repeated ids or names`() {
        assertTrue(foods.size >= 130, "${foods.size}")
        assertEquals(foods.size, foods.map { it.id }.toSet().size)
        assertEquals(foods.size, foods.map { it.name }.toSet().size)
    }

    @Test
    fun `the energy matches the macronutrients`() {
        // Alcohol is the only energy that is not in the table.
        val wrong = foods.filter { it.id !in setOf("beer", "wine") }.filter { food ->
            val n = food.per100g
            val expected = 4 * n.protein + 4 * n.carbs + 9 * n.fat + 2 * n.fiber
            kotlin.math.abs(expected - n.kcal) > maxOf(12.0, n.kcal * 0.15)
        }
        assertTrue(wrong.isEmpty(), "$wrong")
    }

    @Test
    fun `nothing weighs more than itself`() {
        assertTrue(foods.all { with(it.per100g) { protein + carbs + fat + fiber } <= 101 })
        assertTrue(foods.all { it.portionGrams > 0 && it.portionLabel.isNotBlank() })
    }

    @Test
    fun `search ignores accents and case and puts the closest first`() {
        fun search(text: String) = FoodSearch.search(foods, text, limit = 5).map { it.id }
        assertEquals("tuna_fresh", search("ATUN").first())
        assertEquals("tuna_canned", search("atun lata").first())
        assertEquals("yogurt_greek", search("griego").first())
        assertTrue("chicken_breast" in search("pechuga pollo"))
        assertEquals(emptyList<String>(), search("zzz"))
        assertEquals(5, search("a").size)
        assertEquals("cafe con leche y pinon", FoodSearch.normalize("  Café con  LECHE y Piñón "))
    }

    @Test
    fun `a portion and its grams give the same nutrients`() {
        val egg = FoodCatalog.byId.getValue("egg")
        assertEquals(egg.nutrients(egg.portionGrams), egg.nutrients(egg.portionGrams * 2) * 0.5)
        assertEquals(egg.per100g, egg.nutrients(100.0))
    }

    @Test
    fun `impossible foods are rejected`() {
        fun food(name: String = "x", kcal: Double = 100.0, protein: Double = 1.0) =
            Food("x", name, Nutrients(kcal, protein, 1.0, 1.0, 0.0), 100.0, "ración")
        assertThrows(IllegalArgumentException::class.java) { food(name = " ") }
        assertThrows(IllegalArgumentException::class.java) { food(kcal = 901.0) }
        assertThrows(IllegalArgumentException::class.java) { food(protein = -1.0) }
        assertThrows(IllegalArgumentException::class.java) { food(protein = 101.0) }
        assertThrows(IllegalArgumentException::class.java) { food().nutrients(-1.0) }
    }
}
