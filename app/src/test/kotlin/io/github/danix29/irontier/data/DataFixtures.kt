package io.github.danix29.irontier.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.local.AppDatabase
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.Station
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
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.session.Workout
import java.io.File
import java.time.DayOfWeek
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

internal val DETAILED_EXERCISE =
    RoutineExercise("bench_press", 3, SetTarget(6..10, 2), 120, weightKg = 62.5, tempo = Tempo(3, 1, 1, 0), superset = 1)

internal val DAY: LocalDate = LocalDate.of(2026, 12, 28)

internal val CUSTOM_FOOD = Food("custom_food_1", "Bizcocho de la abuela", Nutrients(380.0, 7.0, 50.0, 16.0, 1.5), 80.0, "1 trozo", true)

internal val FOOD_ENTRY = FoodEntry(
    date = DAY,
    slot = MealSlot.SNACK,
    name = CUSTOM_FOOD.name,
    grams = 80.0,
    nutrients = Nutrients(304.0, 5.6, 40.0, 12.8, 1.2),
    loggedAt = NOW,
    foodId = CUSTOM_FOOD.id,
)

internal val MY_GYM = GymCatalog.BASIC_FIT_HILADOS.copy(
    id = "my_gym",
    name = "Garaje",
    address = "",
    stations = mapOf(Station.BENCH to 1, Station.DUMBBELLS to 1),
    loads = GymLoads(barKg = 15.0, platesKg = listOf(10.0, 5.0), dumbbellMaxKg = 20.0),
    // A gym of the user keeps the curve it was copied with, whatever later versions of the catalog say.
    crowd = GymCatalog.BASIC_FIT_HILADOS.crowd + mapOf(
        DayOfWeek.SATURDAY to listOf(0, 0, 0, 0, 0, 0, 2, 9, 21, 23, 35, 61, 65, 56, 37, 17, 20, 24, 30, 36, 36, 8, 2, 2),
        DayOfWeek.SUNDAY to listOf(0, 0, 0, 0, 0, 0, 2, 4, 9, 26, 26, 44, 55, 50, 34, 18, 12, 15, 22, 34, 36, 9, 2, 2),
    ),
    isBuiltIn = false,
)

internal val REPORT = OccupancyReport(MY_GYM.id, DayOfWeek.MONDAY, 19, OccupancyLevel.FULL, NOW)

internal val PULL_UP_MARK = BaselineMark("pull_up", NOW, weightKg = 10.0, reps = 5, variant = CalisthenicsVariant.PULL_UP_WEIGHTED)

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
