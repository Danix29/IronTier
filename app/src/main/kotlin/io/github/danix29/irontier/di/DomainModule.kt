package io.github.danix29.irontier.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.domain.checkin.CheckInVerifier
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.session.ObserveActiveWorkout
import io.github.danix29.irontier.domain.session.StartWorkout
import io.github.danix29.irontier.domain.social.ObserveSnapshot
import io.github.danix29.irontier.domain.social.SnapshotFactory
import io.github.danix29.irontier.domain.tier.RankMemory
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.CelebrateRanks
import io.github.danix29.irontier.domain.usecase.FindSubstitutes
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.LoadCoachContext
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import io.github.danix29.irontier.domain.usecase.ObserveNutritionDay
import io.github.danix29.irontier.domain.usecase.PrepareWorkout
import java.time.Clock
import java.time.ZoneId
import javax.inject.Singleton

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
        baselines: BaselineRepository,
        clock: Clock,
    ) = ObserveAnatomyMap(profiles, exercises, workouts, baselines, TierCalculator(), RecoveryCalculator(), clock)

    @Provides
    fun celebrateRanks(memory: RankMemory) = CelebrateRanks(memory)

    @Provides
    @Singleton
    fun generateWeeklyPlan(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        mobility: MobilityRepository,
        baselines: BaselineRepository,
        clock: Clock,
    ) = GenerateWeeklyPlan(profiles, exercises, workouts, mobility, baselines, TierCalculator(), RoutineGenerator(), clock)

    @Provides
    fun observeActiveWorkout(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        gyms: GymProfileRepository,
        clock: Clock,
    ) = ObserveActiveWorkout(profiles, exercises, workouts, gyms, ProgressionEngine(), clock)

    @Provides
    fun findSubstitutes(contexts: LoadCoachContext) = FindSubstitutes(contexts)

    @Provides
    fun loadCoachContext(
        profiles: ProfileRepository,
        exercises: ExerciseRepository,
        workouts: WorkoutRepository,
        mobility: MobilityRepository,
        baselines: BaselineRepository,
        coach: CoachRepository,
        gyms: GymProfileRepository,
        settings: SettingsRepository,
        clock: Clock,
        zone: ZoneId,
    ) = LoadCoachContext(
        profiles, exercises, workouts, mobility, baselines, coach, gyms, settings, RecoveryCalculator(), clock, zone,
    )

    @Provides
    fun prepareWorkout(
        contexts: LoadCoachContext,
        generatePlan: GenerateWeeklyPlan,
        routines: RoutineRepository,
        settings: SettingsRepository,
    ) = PrepareWorkout(contexts, generatePlan, routines, settings)

    @Provides
    fun observeNutritionDay(
        profiles: ProfileRepository,
        workouts: WorkoutRepository,
        diary: DiaryRepository,
        calculator: NutritionCalculator,
        zone: ZoneId,
    ) = ObserveNutritionDay(profiles, workouts, diary, calculator, zone)

    @Provides
    fun startWorkout(
        checkIns: CheckInRepository,
        workouts: WorkoutRepository,
        gym: GymRepository,
        verifier: CheckInVerifier,
        clock: Clock,
    ) = StartWorkout(checkIns, workouts, gym, verifier, clock)
}
