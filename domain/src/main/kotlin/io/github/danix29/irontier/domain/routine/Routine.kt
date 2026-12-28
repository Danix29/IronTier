package io.github.danix29.irontier.domain.routine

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

data class RoutineExercise(val exerciseId: String, val sets: Int, val target: SetTarget, val restSeconds: Int) {
    init {
        require(exerciseId.isNotBlank()) { "exerciseId must not be blank" }
        require(sets in SETS_RANGE) { "sets must be in $SETS_RANGE, was $sets" }
        require(restSeconds in REST_RANGE_SECONDS) { "restSeconds must be in $REST_RANGE_SECONDS, was $restSeconds" }
    }

    companion object {
        val SETS_RANGE = 1..20
        val REST_RANGE_SECONDS = 0..900
    }
}
