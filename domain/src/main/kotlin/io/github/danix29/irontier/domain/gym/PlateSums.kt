package io.github.danix29.irontier.domain.gym

import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Everything that fits on one side of a bar, with the fewest plates: the exact solution of the coin change problem,
 * because taking always the heaviest one fails with sets like 25 and 15. Cost O(limit x plates), once per gym.
 */
internal class PlateSums(platesKg: List<Double>, limitKg: Double) {
    private val plates = platesKg.map { (it * UNITS_PER_KG).roundToInt() }.distinct().sortedDescending()
    private val step = plates.reduce(::commonDivisor)

    /** Plate to add last to reach each sum, counted in [step]. 0 when it cannot be reached. */
    private val lastPlate = IntArray((limitKg * UNITS_PER_KG / step).toInt() + 1)

    init {
        val count = IntArray(lastPlate.size) { if (it == 0) 0 else UNREACHABLE }
        for (sum in 1..lastPlate.lastIndex) for (plate in plates) {
            val before = sum - plate / step
            if (before >= 0 && count[before] + 1 < count[sum]) {
                count[sum] = count[before] + 1
                lastPlate[sum] = plate
            }
        }
    }

    /** The heaviest sum without going over [kg]. */
    fun atMost(kg: Double): Double = toKg(indexAtMost(kg))

    /** The lightest sum over [kg], or null past the limit. */
    fun over(kg: Double): Double? = (indexOf(kg) + 1..lastPlate.lastIndex).firstOrNull { lastPlate[it] > 0 }?.let(::toKg)

    /** Plates of [atMost], heaviest first. */
    fun platesFor(kg: Double): List<Double> = buildList {
        var sum = indexAtMost(kg)
        while (sum > 0) {
            add(lastPlate[sum] / UNITS_PER_KG)
            sum -= lastPlate[sum] / step
        }
    }.sortedDescending()

    private fun indexOf(kg: Double): Int = floor(kg * UNITS_PER_KG / step + TOLERANCE).coerceIn(0.0, lastPlate.lastIndex.toDouble()).toInt()

    private fun indexAtMost(kg: Double): Int {
        var index = indexOf(kg)
        while (index > 0 && lastPlate[index] == 0) index--
        return index
    }

    private fun toKg(index: Int): Double = index * step / UNITS_PER_KG

    private companion object {
        /** Ten grams, enough for any plate on sale. */
        const val UNITS_PER_KG = 100.0
        const val TOLERANCE = 1e-6
        const val UNREACHABLE = Int.MAX_VALUE - 1

        fun commonDivisor(a: Int, b: Int): Int = if (b == 0) a else commonDivisor(b, a % b)
    }
}
