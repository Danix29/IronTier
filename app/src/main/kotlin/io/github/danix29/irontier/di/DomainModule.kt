package io.github.danix29.irontier.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.domain.checkin.CheckInVerifier
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import java.time.Clock

/** The domain knows nothing about Hilt, so its classes are built here. */
@Module
@InstallIn(SingletonComponent::class)
internal object DomainModule {
    @Provides
    fun clock(): Clock = Clock.systemUTC()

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
}
