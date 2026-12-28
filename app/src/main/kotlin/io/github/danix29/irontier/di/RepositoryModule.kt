package io.github.danix29.irontier.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.data.device.AlarmRestTimer
import io.github.danix29.irontier.data.device.FusedLocationProvider
import io.github.danix29.irontier.data.device.NotificationSound
import io.github.danix29.irontier.data.device.RestSound
import io.github.danix29.irontier.data.device.Vibrations
import io.github.danix29.irontier.data.device.WebpPhotoCompressor
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.repository.RoomBaselineRepository
import io.github.danix29.irontier.data.repository.RoomCheckInRepository
import io.github.danix29.irontier.data.repository.RoomDiaryRepository
import io.github.danix29.irontier.data.repository.RoomExerciseRepository
import io.github.danix29.irontier.data.repository.RoomFoodRepository
import io.github.danix29.irontier.data.repository.RoomGymProfileRepository
import io.github.danix29.irontier.data.repository.RoomMobilityRepository
import io.github.danix29.irontier.data.repository.RoomRoutineRepository
import io.github.danix29.irontier.data.repository.RoomWorkoutRepository
import io.github.danix29.irontier.data.social.CloudAccountRepository
import io.github.danix29.irontier.data.social.CloudCircleRepository
import io.github.danix29.irontier.data.social.CloudCrowd
import io.github.danix29.irontier.data.social.CloudGhostRepository
import io.github.danix29.irontier.data.social.CommunityCrowd
import io.github.danix29.irontier.data.social.KeystoreSeedCipher
import io.github.danix29.irontier.data.social.OkHttpLiveRooms
import io.github.danix29.irontier.data.social.SeedCipher
import io.github.danix29.irontier.domain.checkin.LocationProvider
import io.github.danix29.irontier.domain.checkin.PhotoCompressor
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.session.RestTimer
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.GhostRepository
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.RoomSignals
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.domain.tier.RankMemory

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
    fun ranks(store: UserPreferencesStore): RankMemory

    @Binds
    fun coach(store: UserPreferencesStore): CoachRepository

    @Binds
    fun baselines(repository: RoomBaselineRepository): BaselineRepository

    @Binds
    fun gymProfiles(repository: RoomGymProfileRepository): GymProfileRepository

    @Binds
    fun communityCrowd(crowd: CloudCrowd): CommunityCrowd

    @Binds
    fun foods(repository: RoomFoodRepository): FoodRepository

    @Binds
    fun diary(repository: RoomDiaryRepository): DiaryRepository

    @Binds
    fun location(provider: FusedLocationProvider): LocationProvider

    @Binds
    fun photoCompressor(compressor: WebpPhotoCompressor): PhotoCompressor

    @Binds
    fun restTimer(timer: AlarmRestTimer): RestTimer

    @Binds
    fun restSound(sound: NotificationSound): RestSound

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

    @Binds
    fun roomSignals(vibrations: Vibrations): RoomSignals

    @Binds
    fun socialAccount(repository: CloudAccountRepository): SocialAccountRepository

    @Binds
    fun circle(repository: CloudCircleRepository): CircleRepository

    @Binds
    fun ghosts(repository: CloudGhostRepository): GhostRepository

    @Binds
    fun liveRooms(rooms: OkHttpLiveRooms): LiveRooms
}

/** On its own, because tests outside a phone have no Keystore. */
@Module
@InstallIn(SingletonComponent::class)
internal interface KeystoreModule {
    @Binds
    fun seedCipher(cipher: KeystoreSeedCipher): SeedCipher
}
