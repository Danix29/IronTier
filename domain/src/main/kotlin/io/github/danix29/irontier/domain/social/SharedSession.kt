package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import java.time.Duration

/**
 * What friends get of a finished session.
 *
 * @property id start time in milliseconds: unlike the local id, it is still unique after reinstalling the app.
 * @property volumeKg external load only. Adding body weight would reveal it.
 * @property location null when hidden.
 */
data class SharedSession(
    val id: Long,
    val workout: GhostWorkout,
    val durationSeconds: Int,
    val sets: Int,
    val volumeKg: Double,
    val records: Int,
    val isGymVerified: Boolean,
    val location: GeoPoint?,
) {
    companion object {
        /**
         * @param history earlier sets of the same exercises, to count personal records.
         * @return null when no set belongs to a known exercise.
         */
        fun of(
            finished: FinishedSession,
            history: List<PerformedSet>,
            exercises: Map<String, Exercise>,
            hideLocation: Boolean,
        ): SharedSession? {
            val session = finished.session
            val endedAt = session.endedAt ?: return null
            val sets = finished.sets.filter { it.exerciseId in exercises }.sortedBy { it.completedAt }
            if (sets.isEmpty()) return null
            return SharedSession(
                id = session.startedAt.toEpochMilli(),
                workout = GhostWorkout.of(session.title, endedAt, sets, exercises),
                durationSeconds = Duration.between(session.startedAt, endedAt).seconds.toInt(),
                sets = sets.size,
                volumeKg = sets.sumOf { it.weightKg * it.reps },
                records = sets.withIndex().count { (index, set) ->
                    isPersonalRecord(set, history + sets.take(index), exercises.getValue(set.exerciseId))
                },
                isGymVerified = finished.checkIn != null,
                location = finished.checkIn?.point?.takeUnless { hideLocation },
            )
        }
    }
}
