package io.github.danix29.irontier.data.local

import android.util.Log
import io.github.danix29.irontier.data.serialization.GymDto
import io.github.danix29.irontier.data.serialization.StorageJson
import io.github.danix29.irontier.data.serialization.toDomain
import io.github.danix29.irontier.data.serialization.toDto
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.FoodSearch
import io.github.danix29.irontier.domain.nutrition.MealItem
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import kotlinx.serialization.encodeToString

internal fun Exercise.toEntity() = ExerciseEntity(
    id = id,
    name = name,
    mechanic = mechanic,
    equipment = equipment,
    loadType = loadType,
    stimulus = stimulus,
    bodyweightFraction = bodyweightFraction,
    standard = standard,
    minExperience = minExperience,
    isCustom = isCustom,
)

internal fun ExerciseEntity.toDomain() = Exercise(
    id = id,
    name = name,
    mechanic = mechanic,
    equipment = equipment,
    loadType = loadType,
    stimulus = stimulus,
    bodyweightFraction = bodyweightFraction,
    standard = standard,
    minExperience = minExperience,
    isCustom = isCustom,
)

internal fun MobilityDrillEntity.toDomain() = MobilityDrill(id, name, prescription, muscles)

internal fun CheckIn.toEntity() = CheckInEntity(
    id = id,
    latitude = point.latitude,
    longitude = point.longitude,
    accuracyMeters = accuracyMeters,
    capturedAt = capturedAt,
    photoFileName = photoFileName,
)

internal fun CheckInEntity.toDomain() = CheckIn(
    point = GeoPoint(latitude, longitude),
    accuracyMeters = accuracyMeters,
    capturedAt = capturedAt,
    photoFileName = photoFileName,
    id = id,
)

internal fun WorkoutSession.toEntity() = WorkoutSessionEntity(id, startedAt, endedAt, checkInId, title)

internal fun SessionWithExercises.toDomain() = WorkoutSession(
    id = session.id,
    startedAt = session.startedAt,
    endedAt = session.endedAt,
    checkInId = session.checkInId,
    title = session.title,
    exercises = exercises.sortedBy { it.position }.map { it.planned.toDomain() },
)

internal fun FinishedSessionRow.toDomain() = FinishedSession(
    session = SessionWithExercises(session, exercises = emptyList()).toDomain(),
    sets = sets.sortedWith(compareBy({ it.completedAt }, { it.id })).map { it.toDomain() },
    checkIn = checkIn?.toDomain(),
)

internal fun List<RoutineExercise>.toSessionEntities(sessionId: Long): List<SessionExerciseEntity> =
    mapIndexed { position, exercise -> SessionExerciseEntity(sessionId, position, exercise.toColumns()) }

internal fun PerformedSet.toEntity() = PerformedSetEntity(
    sessionId = sessionId,
    exerciseId = exerciseId,
    completedAt = completedAt,
    bodyWeightKg = bodyWeightKg,
    weightKg = weightKg,
    reps = reps,
    durationSeconds = durationSeconds,
    rir = rir,
)

internal fun PerformedSetEntity.toDomain() = PerformedSet(
    sessionId = sessionId,
    exerciseId = exerciseId,
    completedAt = completedAt,
    bodyWeightKg = bodyWeightKg,
    weightKg = weightKg,
    reps = reps,
    durationSeconds = durationSeconds,
    rir = rir,
)

internal fun Routine.toEntity() = RoutineEntity(id, name)

internal fun Routine.toExerciseEntities(): List<RoutineExerciseEntity> =
    exercises.mapIndexed { position, exercise -> RoutineExerciseEntity(id, position, exercise.toColumns()) }

internal fun RoutineWithExercises.toDomain() = Routine(
    name = routine.name,
    // Room does not guarantee the order of a relation.
    exercises = exercises.sortedBy { it.position }.map { it.planned.toDomain() },
    id = routine.id,
)

private fun RoutineExercise.toColumns() =
    PlannedExerciseColumns(exerciseId, sets, target.range.first, target.range.last, target.rir, restSeconds, weightKg, tempo?.toString(), superset)

private fun PlannedExerciseColumns.toDomain() =
    RoutineExercise(exerciseId, sets, SetTarget(targetMin..targetMax, targetRir), restSeconds, weightKg, tempo?.let(Tempo::parse), superset)

internal fun BaselineMark.toEntity() = BaselineMarkEntity(exerciseId, recordedAt, weightKg, reps, durationSeconds, variant)

internal fun BaselineMarkEntity.toDomain() = BaselineMark(exerciseId, recordedAt, weightKg, reps, durationSeconds, variant)

internal fun GymProfile.toEntity() = GymProfileEntity(id, StorageJson.encodeToString(toDto()))

/** Null when it cannot be read, so that a damaged gym does not take the app down. */
internal fun GymProfileEntity.toDomain(): GymProfile? = try {
    StorageJson.decodeFromString<GymDto>(body).toDomain()
} catch (error: IllegalArgumentException) {
    Log.w("GymProfileEntity", "stored gym is damaged: ${error.javaClass.simpleName}")
    null
}

internal fun OccupancyReport.toEntity() =
    OccupancyReportEntity(gymId = gymId, dayOfWeek = dayOfWeek, hour = hour, level = level, reportedAt = reportedAt)

internal fun OccupancyReportEntity.toDomain() = OccupancyReport(gymId, dayOfWeek, hour, level, reportedAt)

private fun Nutrients.toColumns() = NutrientColumns(kcal, protein, carbs, fat, fiber)

private fun NutrientColumns.toDomain() = Nutrients(kcal, protein, carbs, fat, fiber)

internal fun Food.toEntity() =
    FoodEntity(id, name, FoodSearch.normalize(name), per100g.toColumns(), portionGrams, portionLabel, isCustom)

internal fun FoodEntity.toDomain() = Food(id, name, per100g.toDomain(), portionGrams, portionLabel, isCustom)

internal fun FoodEntry.toEntity() = FoodEntryEntity(id, date, slot, foodId, name, grams, nutrients.toColumns(), loggedAt)

internal fun FoodEntryEntity.toDomain() = FoodEntry(date, slot, name, grams, nutrients.toDomain(), loggedAt, foodId, id)

internal fun WaterEntry.toEntity() = WaterEntryEntity(id, date, milliliters, loggedAt)

internal fun WaterEntryEntity.toDomain() = WaterEntry(date, milliliters, loggedAt, id)

internal fun SavedMeal.toEntity() = MealEntity(id, name)

internal fun SavedMeal.toItemEntities(): List<MealItemEntity> =
    items.mapIndexed { position, item -> MealItemEntity(id, position, item.foodId, item.grams) }

internal fun MealWithItems.toDomain() =
    SavedMeal(meal.name, items.sortedBy { it.position }.map { MealItem(it.foodId, it.grams) }, meal.id)
