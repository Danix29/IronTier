package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.coach.WarmUpDesigner
import io.github.danix29.irontier.domain.model.MuscleGroup

/** Mobility for the muscles of the day, then approach sets for the loaded compounds. */
class WarmUpPlanner {
    fun plan(exercises: List<PlannedExercise>, drills: List<MobilityDrill>): WarmUp = WarmUp(
        drills = drillsFor(exercises.flatMapTo(mutableSetOf()) { it.exercise.primaryMuscles }, drills),
        rampSets = WarmUpDesigner.ramps(exercises.map { it.exercise to it.suggestion.weightKg }),
    )

    /** The fewest drills that cover the muscles. */
    fun drillsFor(muscles: Set<MuscleGroup>, drills: List<MobilityDrill>): List<MobilityDrill> {
        val pending = muscles.toMutableSet()
        val chosen = mutableListOf<MobilityDrill>()
        while (pending.isNotEmpty() && chosen.size < MAX_DRILLS) {
            val best = drills.maxByOrNull { drill -> drill.muscles.count { it in pending } } ?: break
            if (!pending.removeAll(best.muscles)) break
            chosen += best
        }
        return chosen
    }

    private companion object {
        const val MAX_DRILLS = 5
    }
}
