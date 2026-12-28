package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.model.PerformedSet

/** A routine the user can edit. Unlike [WeeklyPlan], it stores what to do, not what to suggest today. */
data class Routine(val name: String, val exercises: List<RoutineExercise>, val id: Long = NEW_ID) {
    init {
        require(name.isNotBlank()) { "name must not be blank" }
        require(name.length <= MAX_NAME_LENGTH) { "name is longer than $MAX_NAME_LENGTH characters" }
    }

    /** An unsaved copy with the same exercises. */
    fun duplicate(newName: String): Routine = copy(name = newName, id = NEW_ID)

    companion object {
        const val NEW_ID = 0L
        const val MAX_NAME_LENGTH = 80
    }
}

/**
 * @property weightKg load decided when planning; null leaves it to the progression.
 * @property superset exercises with the same number are done in turns.
 */
data class RoutineExercise(
    val exerciseId: String,
    val sets: Int,
    val target: SetTarget,
    val restSeconds: Int,
    val weightKg: Double? = null,
    val tempo: Tempo? = null,
    val superset: Int? = null,
) {
    init {
        require(exerciseId.isNotBlank()) { "exerciseId must not be blank" }
        require(sets in SETS_RANGE) { "sets must be in $SETS_RANGE, was $sets" }
        require(weightKg == null || weightKg in 0.0..PerformedSet.MAX_WEIGHT_KG) { "weightKg out of range: $weightKg" }
        require(restSeconds in REST_RANGE_SECONDS) { "restSeconds must be in $REST_RANGE_SECONDS, was $restSeconds" }
    }

    companion object {
        val SETS_RANGE = 1..20
        val REST_RANGE_SECONDS = 0..900
    }
}
