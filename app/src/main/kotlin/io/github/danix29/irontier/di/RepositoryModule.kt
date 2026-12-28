package io.github.danix29.irontier.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.repository.RoomCheckInRepository
import io.github.danix29.irontier.data.repository.RoomExerciseRepository
import io.github.danix29.irontier.data.repository.RoomMobilityRepository
import io.github.danix29.irontier.data.repository.RoomRoutineRepository
import io.github.danix29.irontier.data.repository.RoomWorkoutRepository
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository

@Module
@InstallIn(SingletonComponent::class)
internal interface RepositoryModule {
    @Binds
    fun profiles(store: UserPreferencesStore): ProfileRepository

    @Binds
    fun gym(store: UserPreferencesStore): GymRepository

    @Binds
    fun exercises(repository: RoomExerciseRepository): ExerciseRepository

    @Binds
    fun mobility(repository: RoomMobilityRepository): MobilityRepository

    @Binds
    fun routines(repository: RoomRoutineRepository): RoutineRepository

    @Binds
    fun workouts(repository: RoomWorkoutRepository): WorkoutRepository

    @Binds
    fun checkIns(repository: RoomCheckInRepository): CheckInRepository
}
