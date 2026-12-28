package io.github.danix29.irontier.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.danix29.irontier.data.backup.LocalBackupRepository
import io.github.danix29.irontier.data.local.AppDatabase
import io.github.danix29.irontier.data.local.BaselineDao
import io.github.danix29.irontier.data.local.CheckInDao
import io.github.danix29.irontier.data.local.DiaryDao
import io.github.danix29.irontier.data.local.ExerciseDao
import io.github.danix29.irontier.data.local.FoodDao
import io.github.danix29.irontier.data.local.GymDao
import io.github.danix29.irontier.data.local.MobilityDao
import io.github.danix29.irontier.data.local.PhotoStore
import io.github.danix29.irontier.data.local.RoutineDao
import io.github.danix29.irontier.data.local.SocialDao
import io.github.danix29.irontier.data.local.WorkoutDao
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.domain.repository.BackupRepository
import java.io.File
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers

@Module
@InstallIn(SingletonComponent::class)
internal object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.FILE_NAME)
            .addCallback(AppDatabase.SeedOnCreate)
            .build()

    @Provides
    fun exerciseDao(database: AppDatabase): ExerciseDao = database.exercises()

    @Provides
    fun mobilityDao(database: AppDatabase): MobilityDao = database.mobility()

    @Provides
    fun routineDao(database: AppDatabase): RoutineDao = database.routines()

    @Provides
    fun workoutDao(database: AppDatabase): WorkoutDao = database.workouts()

    @Provides
    fun checkInDao(database: AppDatabase): CheckInDao = database.checkIns()

    @Provides
    fun socialDao(database: AppDatabase): SocialDao = database.social()

    @Provides
    fun baselineDao(database: AppDatabase): BaselineDao = database.baselines()

    @Provides
    fun gymDao(database: AppDatabase): GymDao = database.gyms()

    @Provides
    fun foodDao(database: AppDatabase): FoodDao = database.foods()

    @Provides
    fun diaryDao(database: AppDatabase): DiaryDao = database.diary()

    @Provides
    fun photoStore(@ApplicationContext context: Context) = PhotoStore(File(context.filesDir, "checkins"))

    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { context.preferencesDataStoreFile(UserPreferencesStore.FILE_NAME) },
    )

    @Provides
    @Singleton
    fun backupRepository(
        database: AppDatabase,
        preferences: UserPreferencesStore,
        photos: PhotoStore,
        clock: Clock,
    ): BackupRepository = LocalBackupRepository(database, preferences, photos, clock, Dispatchers.IO)
}
