package io.github.danix29.irontier.domain.nutrition

/** Energy in kcal and the rest in grams. */
data class Nutrients(val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fiber: Double) {
    operator fun plus(other: Nutrients) =
        Nutrients(kcal + other.kcal, protein + other.protein, carbs + other.carbs, fat + other.fat, fiber + other.fiber)

    operator fun times(factor: Double) =
        Nutrients(kcal * factor, protein * factor, carbs * factor, fat * factor, fiber * factor)

    companion object {
        val ZERO = Nutrients(0.0, 0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * @property portionGrams weight of the usual portion, called [portionLabel] in Spanish like the rest of the catalog.
 * @property isCustom created by the user.
 */
data class Food(
    val id: String,
    val name: String,
    val per100g: Nutrients,
    val portionGrams: Double,
    val portionLabel: String,
    val isCustom: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(name.isNotBlank() && name.length <= MAX_NAME_LENGTH) { "invalid name" }
        require(per100g.kcal in 0.0..MAX_KCAL) { "kcal out of range: ${per100g.kcal}" }
        require(with(per100g) { listOf(protein, carbs, fat, fiber) }.all { it in 0.0..100.0 }) { "grams must be in 0..100: $per100g" }
        require(portionGrams in 1.0..MAX_GRAMS) { "portionGrams out of range: $portionGrams" }
    }

    fun nutrients(grams: Double): Nutrients {
        require(grams >= 0) { "grams must not be negative, was $grams" }
        return per100g * (grams / 100)
    }

    companion object {
        const val MAX_NAME_LENGTH = 80
        const val MAX_KCAL = 900.0
        const val MAX_GRAMS = 5000.0
    }
}

object FoodSearch {
    private const val ACCENTED = "áàäâéèëêíìïîóòöôúùüûñç"
    private const val PLAIN = "aaaaeeeeiiiioooouuuunc"

    /** Lower case, without accents or repeated spaces, so that "atun" finds "Atún". */
    fun normalize(text: String): String = text.lowercase()
        .map { letter -> ACCENTED.indexOf(letter).let { if (it < 0) letter else PLAIN[it] } }
        .joinToString("")
        .split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    /** Foods with every word of [query]; those that start with it go first and then the shortest names. */
    fun search(foods: List<Food>, query: String, limit: Int): List<Food> {
        val text = normalize(query)
        val words = text.split(' ')
        return foods
            .map { it to normalize(it.name) }
            .filter { (_, name) -> words.all { it in name } }
            .sortedWith(
                compareBy(
                    { (_, name) -> if (name.startsWith(text)) 0 else if (" $text" in name) 1 else 2 },
                    { (_, name) -> name.length },
                    { (_, name) -> name },
                ),
            )
            .take(limit)
            .map { it.first }
    }
}
