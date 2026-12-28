package io.github.danix29.irontier.domain.routine

import kotlin.math.floor

/** Smallest realistic jump: light dumbbells move in 1 kg steps, plates in 2.5 kg. */
internal fun loadStepKg(weightKg: Double): Double = if (weightKg < LIGHT_LOAD_KG) 1.0 else 2.5

/** Rounds down to a weight that can be loaded, never below one step. */
internal fun loadableWeightKg(weightKg: Double): Double {
    val step = loadStepKg(weightKg)
    return (floor(weightKg / step + ROUNDING_TOLERANCE) * step).coerceAtLeast(step)
}

private const val LIGHT_LOAD_KG = 20.0
private const val ROUNDING_TOLERANCE = 1e-9
