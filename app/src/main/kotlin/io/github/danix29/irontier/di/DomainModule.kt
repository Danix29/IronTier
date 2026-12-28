package io.github.danix29.irontier.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.domain.checkin.CheckInVerifier
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.routine.WarmUpPlanner
import io.github.danix29.irontier.domain.session.ObserveActiveWorkout
import io.github.danix29.irontier.domain.session.StartWorkout
import io.github.danix29.irontier.domain.social.ObserveSnapshot
import io.github.danix29.irontier.domain.social.SnapshotFactory
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import java.time.Clock
import java.time.ZoneId

/** The domain knows nothing about Hilt, so its classes are built here. */
@Module
@InstallIn(SingletonComponent::class)
internal object DomainModule {
    @Provides
    fun clock(): Clock = Clock.systemUTC()

    @Provides
    fun zone(): ZoneId = ZoneId.systemDefault()

    @Provides
    fun observeSnapshot(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        clock: Clock,
        zone: ZoneId,
    ) = ObserveSnapshot(profiles, exercises, workouts, SnapshotFactory(TierCalculator(), zone), clock, zone)

    @Provides
    fun checkInVerifier() = CheckInVerifier()

    @Provides
    fun nutritionCalculator() = NutritionCalculator()

    @Provides
    fun observeAnatomyMap(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        clock: Clock,
    ) = ObserveAnatomyMap(profiles, exercises, workouts, TierCalculator(), RecoveryCalculator(), clock)

    @Provides
    fun generateWeeklyPlan(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        mobility: MobilityRepository,
        clock: Clock,
    ) = GenerateWeeklyPlan(profiles, exercises, workouts, mobility, TierCalculator(), RoutineGenerator(), clock)

    @Provides
    fun observeActiveWorkout(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        clock: Clock,
    ) = ObserveActiveWorkout(profiles, exercises, workouts, ProgressionEngine(), WarmUpPlanner(), clock)

    @Provides
    fun startWorkout(
        checkIns: CheckInRepository,
        workouts: WorkoutRepository,
        gym: GymRepository,
        verifier: CheckInVerifier,
        clock: Clock,
    ) = StartWorkout(checkIns, workouts, gym, verifier, clock)
}
