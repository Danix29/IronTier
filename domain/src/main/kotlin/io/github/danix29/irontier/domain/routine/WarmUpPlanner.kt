package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic

/** Mobility for the muscles of the day, then approach sets for the first two loaded compounds. */
class WarmUpPlanner {
    fun plan(exercises: List<PlannedExercise>, drills: List<MobilityDrill>): WarmUp =
        WarmUp(drillsFor(exercises, drills), rampSetsFor(exercises))

    private fun drillsFor(exercises: List<PlannedExercise>, drills: List<MobilityDrill>): List<MobilityDrill> {
        val pending = exercises.flatMap { it.exercise.primaryMuscles }.toMutableSet()
        val chosen = mutableListOf<MobilityDrill>()
        while (pending.isNotEmpty() && chosen.size < MAX_DRILLS) {
            val best = drills.maxByOrNull { drill -> drill.muscles.count { it in pending } } ?: break
            if (!pending.removeAll(best.muscles)) break
            chosen += best
        }
        return chosen
    }

    private fun rampSetsFor(exercises: List<PlannedExercise>): List<RampSet> {
        val compounds = exercises.filter {
            it.exercise.mechanic == Mechanic.COMPOUND && it.exercise.loadType == LoadType.EXTERNAL
        }
        val first = compounds.getOrNull(0)?.let { rampFor(it, FULL_RAMP) }.orEmpty()
        val second = compounds.getOrNull(1)?.let { rampFor(it, SHORT_RAMP) }.orEmpty()
        return first + second
    }

    private fun rampFor(planned: PlannedExercise, ramp: List<RampStep>): List<RampSet> {
        val working = planned.suggestion.weightKg
            ?: return ramp.map { RampSet(planned.exercise.id, it.percent, it.reps, weightKg = null) }
        val minimum = if (planned.exercise.equipment == Equipment.BARBELL) EMPTY_BAR_KG else 0.0
        return ramp
            .map { step ->
                val weight = loadableWeightKg(working * step.percent / 100).coerceAtLeast(minimum)
                RampSet(planned.exercise.id, step.percent, step.reps, weight)
            }
            .filter { it.weightKg!! < working }
            .distinctBy { it.weightKg }
    }

    private data class RampStep(val percent: Int, val reps: Int)

    private companion object {
        const val MAX_DRILLS = 5
        const val EMPTY_BAR_KG = 20.0
        val FULL_RAMP = listOf(RampStep(50, 8), RampStep(70, 5), RampStep(85, 2))
        val SHORT_RAMP = listOf(RampStep(70, 5))
    }
}
