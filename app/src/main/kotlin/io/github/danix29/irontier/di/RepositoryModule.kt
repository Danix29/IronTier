package io.github.danix29.irontier.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.data.device.AlarmRestTimer
import io.github.danix29.irontier.data.device.FusedLocationProvider
import io.github.danix29.irontier.data.device.WebpPhotoCompressor
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.repository.RoomCheckInRepository
import io.github.danix29.irontier.data.repository.RoomExerciseRepository
import io.github.danix29.irontier.data.repository.RoomMobilityRepository
import io.github.danix29.irontier.data.repository.RoomRoutineRepository
import io.github.danix29.irontier.data.repository.RoomWorkoutRepository
import io.github.danix29.irontier.domain.checkin.LocationProvider
import io.github.danix29.irontier.domain.checkin.PhotoCompressor
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.session.RestTimer

@Module
@InstallIn(SingletonComponent::class)
internal interface RepositoryModule {
    @Binds
    fun profiles(store: UserPreferencesStore): ProfileRepository

    @Binds
    fun gym(store: UserPreferencesStore): GymRepository

    @Binds
    fun settings(store: UserPreferencesStore): SettingsRepository

    @Binds
    fun location(provider: FusedLocationProvider): LocationProvider

    @Binds
    fun photoCompressor(compressor: WebpPhotoCompressor): PhotoCompressor

    @Binds
    fun restTimer(timer: AlarmRestTimer): RestTimer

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
