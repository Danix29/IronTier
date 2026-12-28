package io.github.danix29.irontier.domain.session

import io.github.danix29.irontier.domain.routine.RoutineExercise
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow

/** What the user is about to train. An empty list is a free session. */
data class Workout(val title: String, val exercises: List<RoutineExercise>)

data class RestPeriod(val endsAt: Instant, val total: Duration) {
    fun remaining(now: Instant): Duration = Duration.between(now, endsAt).coerceIn(Duration.ZERO, MAX)

    fun isOver(now: Instant): Boolean = now >= endsAt

    companion object {
        val MAX: Duration = Duration.ofMinutes(30)
    }
}

interface RestTimer {
    /** The rest in progress or just finished; null after [stop]. */
    val rest: Flow<RestPeriod?>

    suspend fun start(duration: Duration)

    /** Moves the end of the current rest. Does nothing without one. */
    suspend fun extend(by: Duration)

    suspend fun stop()
}
