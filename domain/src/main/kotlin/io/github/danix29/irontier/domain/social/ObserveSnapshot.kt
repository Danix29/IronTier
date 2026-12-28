package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** What friends see of the user, always up to date and calculated away from the screen. Emits null until there is a profile. */
class ObserveSnapshot(
    private val profiles: ProfileRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val factory: SnapshotFactory,
    private val clock: Clock,
    private val zone: ZoneId,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    operator fun invoke(privacy: Flow<SocialPrivacy>): Flow<SocialSnapshot?> = flow { emitAll(snapshots(privacy)) }.flowOn(dispatcher)

    /** Its window starts now, so every collection needs its own. */
    private fun snapshots(privacy: Flow<SocialPrivacy>): Flow<SocialSnapshot?> = combine(
        profiles.profile,
        exercises.exercises,
        workouts.setsSince(clock.instant() - TierCalculator.STRENGTH_WINDOW),
        workouts.verifiedStarts,
        privacy,
    ) { profile, exercises, sets, starts, current ->
        if (profile == null) return@combine null
        factory.create(
            profile = profile,
            sets = sets,
            exercises = exercises.associateBy { it.id },
            verifiedDays = starts.map { it.atZone(zone).toLocalDate() },
            hideBodyWeight = current.hideBodyWeight,
            now = clock.instant(),
        )
    }.distinctUntilChanged()
}
