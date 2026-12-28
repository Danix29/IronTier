package io.github.danix29.irontier.presentation.nutrition

import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.toDecimalOrNull

/** A custom food copied from its label. */
data class FoodForm(
    val name: String = "",
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val portion: String = "100",
    val id: String? = null,
) {
    /** Null while something is missing or impossible. */
    fun toFood(portionLabel: String, newId: () -> String): Food? {
        if (name.isBlank()) return null
        val energy = kcal.toDecimalOrNull()?.takeIf { it in 0.0..Food.MAX_KCAL } ?: return null
        val macros = listOf(protein, carbs, fat).map { it.toDecimalOrNull()?.takeIf { grams -> grams in 0.0..100.0 } ?: return null }
        if (macros.sum() > MAX_MACROS) return null
        val portionGrams = portion.toDecimalOrNull()?.takeIf { it in 1.0..Food.MAX_GRAMS } ?: return null
        return Food(
            id = id ?: newId(),
            name = name.trim(),
            per100g = Nutrients(energy, macros[0], macros[1], macros[2], fiber = 0.0),
            portionGrams = portionGrams,
            portionLabel = portionLabel,
            isCustom = true,
        )
    }

    companion object {
        /** Labels are rounded, so the three may add up to a little more than 100 g. */
        private const val MAX_MACROS = 101.0

        fun of(food: Food) = with(food.per100g) {
            FoodForm(
                food.name, formatDecimal(kcal), formatDecimal(protein), formatDecimal(carbs), formatDecimal(fat),
                formatDecimal(food.portionGrams), food.id,
            )
        }
    }
}
