package io.github.danix29.irontier.domain.session

import io.github.danix29.irontier.domain.checkin.CheckInResult
import io.github.danix29.irontier.domain.checkin.CheckInVerifier
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import java.time.Clock
import kotlinx.coroutines.flow.first

/** The only way to open a session: without an accepted check-in there is no workout. */
class StartWorkout(
    private val checkIns: CheckInRepository,
    private val workouts: WorkoutRepository,
    private val gym: GymRepository,
    private val verifier: CheckInVerifier,
    private val clock: Clock,
) {
    suspend fun verify(fix: LocationFix): CheckInResult = verifier.verify(fix, gym.usualGym.first(), clock.instant())

    /** Verifies again, because time has passed since the user saw the result. */
    suspend operator fun invoke(
        workout: Workout,
        fix: LocationFix,
        photo: ByteArray,
        saveAsUsualGym: Boolean,
    ): CheckInResult {
        val result = verify(fix)
        if (result !is CheckInResult.Accepted || workouts.activeSession.first() != null) return result
        if (saveAsUsualGym) gym.saveUsualGym(fix.point)
        workouts.startSession(clock.instant(), checkIns.add(fix, photo), workout)
        return result
    }
}
