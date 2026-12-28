package io.github.danix29.irontier.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.local.AppDatabase
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.session.Workout
import java.io.File
import java.time.Instant
import java.time.LocalDate

internal val NOW: Instant = Instant.parse("2026-12-28T12:00:00Z")
internal val GYM = GeoPoint(40.4168, -3.7038)

internal val PROFILE = UserProfile(
    sex = BiologicalSex.FEMALE,
    birthDate = LocalDate.of(2000, 2, 29),
    weightKg = 61.5,
    heightCm = 168.0,
    experience = ExperienceLevel.INTERMEDIATE,
    goal = TrainingGoal.STRENGTH,
    activity = ActivityLevel.HIGH,
    trainingDaysPerWeek = 4,
)

internal val CUSTOM_EXERCISE = Exercise(
    id = "custom_1",
    name = "Curl araña",
    mechanic = Mechanic.ISOLATION,
    equipment = Equipment.DUMBBELL,
    loadType = LoadType.EXTERNAL,
    stimulus = mapOf(MuscleGroup.BICEPS to 1.0, MuscleGroup.FOREARMS to 0.5),
    isCustom = true,
)

internal val CHECK_IN = CheckIn(GYM, accuracyMeters = 12.5, capturedAt = NOW, photoFileName = "checkin_1.webp")

internal val FIX = LocationFix(GYM, accuracyMeters = 12.5, capturedAt = NOW, isMock = false)

internal val PHOTO = byteArrayOf(1, 2, 3)

internal val WORKOUT = Workout("Torso", listOf(routineExercise("bench_press"), routineExercise("back_squat")))

internal fun routineExercise(id: String) = RoutineExercise(id, sets = 3, target = SetTarget(6..10, 2), restSeconds = 120)

internal fun performedSet(session: Long, exercise: String = "bench_press", at: Instant = NOW) = PerformedSet(
    sessionId = session,
    exerciseId = exercise,
    completedAt = at,
    bodyWeightKg = 61.5,
    rir = 2,
    weightKg = 42.5,
    reps = 8,
)

internal fun inMemoryDatabase(): AppDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
        .addCallback(AppDatabase.SeedOnCreate)
        .build()

internal fun dataStoreIn(folder: File): DataStore<Preferences> =
    PreferenceDataStoreFactory.create { File(folder, "user.preferences_pb") }
