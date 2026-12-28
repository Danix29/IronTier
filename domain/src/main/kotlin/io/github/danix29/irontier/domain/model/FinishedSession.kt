package io.github.danix29.irontier.domain.model

import io.github.danix29.irontier.domain.checkin.CheckIn

/** @property checkIn null when it was deleted after training. */
data class FinishedSession(val session: WorkoutSession, val sets: List<PerformedSet>, val checkIn: CheckIn?) {
    init {
        require(session.endedAt != null) { "the session is still in progress" }
    }
}
