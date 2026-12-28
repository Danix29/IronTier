package io.github.danix29.irontier.domain.model

import io.github.danix29.irontier.domain.routine.RoutineExercise
import java.time.Instant

/**
 * @property endedAt null while the session is in progress.
 * @property exercises what was planned, frozen when the session started. Editing the routine later does not change it.
 */
data class WorkoutSession(
    val id: Long,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val checkInId: Long? = null,
    val title: String = "",
    val exercises: List<RoutineExercise> = emptyList(),
) {
    init {
        require(endedAt == null || endedAt >= startedAt) { "a session cannot end before it starts" }
    }
}
