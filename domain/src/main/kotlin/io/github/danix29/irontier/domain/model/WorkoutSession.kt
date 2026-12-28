package io.github.danix29.irontier.domain.model

import java.time.Instant

/** @property endedAt null while the session is in progress. */
data class WorkoutSession(
    val id: Long,
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val checkInId: Long? = null,
) {
    init {
        require(endedAt == null || endedAt >= startedAt) { "a session cannot end before it starts" }
    }
}
