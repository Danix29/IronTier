package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.MuscleGroup.BICEPS
import io.github.danix29.irontier.domain.model.MuscleGroup.CALVES
import io.github.danix29.irontier.domain.model.MuscleGroup.CHEST
import io.github.danix29.irontier.domain.model.MuscleGroup.CORE
import io.github.danix29.irontier.domain.model.MuscleGroup.DELTS_ANTERIOR
import io.github.danix29.irontier.domain.model.MuscleGroup.DELTS_LATERAL
import io.github.danix29.irontier.domain.model.MuscleGroup.DELTS_POSTERIOR
import io.github.danix29.irontier.domain.model.MuscleGroup.FOREARMS
import io.github.danix29.irontier.domain.model.MuscleGroup.GLUTES
import io.github.danix29.irontier.domain.model.MuscleGroup.HAMSTRINGS
import io.github.danix29.irontier.domain.model.MuscleGroup.LATS
import io.github.danix29.irontier.domain.model.MuscleGroup.LOWER_BACK
import io.github.danix29.irontier.domain.model.MuscleGroup.QUADS
import io.github.danix29.irontier.domain.model.MuscleGroup.TRAPS
import io.github.danix29.irontier.domain.model.MuscleGroup.TRICEPS

enum class DayFocus(val muscles: Set<MuscleGroup>) {
    FULL_BODY(MuscleGroup.entries.toSet()),
    UPPER(
        setOf(CHEST, LATS, TRAPS, DELTS_ANTERIOR, DELTS_LATERAL, DELTS_POSTERIOR, BICEPS, TRICEPS, FOREARMS),
    ),
    LOWER(setOf(QUADS, HAMSTRINGS, GLUTES, CALVES, LOWER_BACK, CORE)),
    PUSH(setOf(CHEST, DELTS_ANTERIOR, DELTS_LATERAL, TRICEPS)),
    PULL(setOf(LATS, TRAPS, DELTS_POSTERIOR, BICEPS, FOREARMS)),
}

data class PlannedExercise(
    val exercise: Exercise,
    val sets: Int,
    val target: SetTarget,
    val restSeconds: Int,
    val suggestion: ProgressionSuggestion,
)

/** @property weightKg null while the working weight is unknown. */
data class RampSet(val exerciseId: String, val percent: Int, val reps: Int, val weightKg: Double?)

data class WarmUp(val drills: List<MobilityDrill>, val rampSets: List<RampSet>)

data class RoutineDay(val focus: DayFocus, val exercises: List<PlannedExercise>, val warmUp: WarmUp) {
    fun toRoutineExercises(): List<RoutineExercise> =
        exercises.map { RoutineExercise(it.exercise.id, it.sets, it.target, it.restSeconds) }
}

/**
 * @property weeklySets hard sets per muscle, counting secondary work at half value.
 * @property belowMinimum muscles that do not reach ten weekly sets with the available days and equipment.
 */
data class WeeklyPlan(
    val days: List<RoutineDay>,
    val weeklySets: Map<MuscleGroup, Double>,
    val belowMinimum: Set<MuscleGroup>,
)
