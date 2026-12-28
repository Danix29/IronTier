package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.serialization.GymDto
import io.github.danix29.irontier.data.serialization.StrengthStandardDto
import io.github.danix29.irontier.data.serialization.toDomain
import io.github.danix29.irontier.data.serialization.toDto
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.coach.Tempo
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.gym.OccupancyReport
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
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealItem
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.nutrition.WaterEntry
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * File format, kept apart from the database so each can change on its own.
 * A missing field means a damaged file, except those with a default, which were added later.
 * Instants are epoch milliseconds.
 */
@Serializable
internal data class BackupDto(
    val format: String,
    val version: Int,
    val exportedAt: Long,
    val profile: ProfileDto?,
    val usualGym: GeoPointDto?,
    val customExercises: List<ExerciseDto>,
    val routines: List<RoutineDto>,
    val checkIns: List<CheckInDto>,
    val sessions: List<SessionDto>,
    val sets: List<SetDto>,
    // Since version 2.
    val marks: List<MarkDto> = emptyList(),
    val gyms: List<GymDto> = emptyList(),
    val activeGymId: String? = null,
    val occupancy: List<OccupancyDto> = emptyList(),
    val coach: CoachDto = CoachDto(),
    val customFoods: List<FoodDto> = emptyList(),
    val meals: List<MealDto> = emptyList(),
    val foodEntries: List<FoodEntryDto> = emptyList(),
    val water: List<WaterDto> = emptyList(),
    val waterAdjustmentMl: Int = 0,
)

@Serializable
internal data class MarkDto(
    val exerciseId: String,
    val recordedAt: Long,
    val weightKg: Double,
    val reps: Int,
    val durationSeconds: Int,
    val variant: CalisthenicsVariant?,
)

@Serializable
internal data class OccupancyDto(
    val gymId: String,
    val dayOfWeek: DayOfWeek,
    val hour: Int,
    val level: OccupancyLevel,
    val reportedAt: Long,
)

@Serializable
internal data class CoachDto(val discomfort: Set<Joint> = emptySet(), val sessionMinutes: Int? = null)

@Serializable
internal data class NutrientsDto(val kcal: Double, val protein: Double, val carbs: Double, val fat: Double, val fiber: Double)

@Serializable
internal data class FoodDto(
    val id: String,
    val name: String,
    val per100g: NutrientsDto,
    val portionGrams: Double,
    val portionLabel: String,
)

@Serializable
internal data class MealDto(val name: String, val items: List<MealItemDto>)

@Serializable
internal data class MealItemDto(val foodId: String, val grams: Double)

@Serializable
internal data class FoodEntryDto(
    val date: String,
    val slot: MealSlot,
    val name: String,
    val grams: Double,
    val nutrients: NutrientsDto,
    val loggedAt: Long,
    val foodId: String?,
)

@Serializable
internal data class WaterDto(val date: String, val milliliters: Int, val loggedAt: Long)

@Serializable
internal data class ProfileDto(
    val sex: BiologicalSex,
    val birthDate: String,
    val weightKg: Double,
    val heightCm: Double,
    val experience: ExperienceLevel,
    val goal: TrainingGoal,
    val activity: ActivityLevel,
    val trainingDaysPerWeek: Int,
    val bodyFatPercent: Double? = null,
    val measurements: MeasurementsDto? = null,
)

@Serializable
internal data class MeasurementsDto(val neckCm: Double, val waistCm: Double, val hipCm: Double?)

@Serializable
internal data class GeoPointDto(val latitude: Double, val longitude: Double)

@Serializable
internal data class ExerciseDto(
    val id: String,
    val name: String,
    val mechanic: Mechanic,
    val equipment: Equipment,
    val loadType: LoadType,
    val stimulus: Map<MuscleGroup, Double>,
    val bodyweightFraction: Double,
    val standard: StrengthStandardDto?,
    val minExperience: ExperienceLevel,
)

@Serializable
internal data class RoutineDto(val id: Long, val name: String, val exercises: List<RoutineExerciseDto>)

@Serializable
internal data class RoutineExerciseDto(
    val exerciseId: String,
    val sets: Int,
    val targetMin: Int,
    val targetMax: Int,
    val targetRir: Int,
    val restSeconds: Int,
    val weightKg: Double? = null,
    val tempo: String? = null,
    val superset: Int? = null,
)

@Serializable
internal data class CheckInDto(
    val id: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val capturedAt: Long,
    val photoFileName: String,
)

@Serializable
internal data class SessionDto(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long?,
    val checkInId: Long?,
    val title: String = "",
    val exercises: List<RoutineExerciseDto> = emptyList(),
)

@Serializable
internal data class SetDto(
    val sessionId: Long,
    val exerciseId: String,
    val completedAt: Long,
    val bodyWeightKg: Double,
    val weightKg: Double,
    val reps: Int,
    val durationSeconds: Int,
    val rir: Int,
)

internal fun UserProfile.toDto() = ProfileDto(
    sex, birthDate.toString(), weightKg, heightCm, experience, goal, activity, trainingDaysPerWeek, bodyFatPercent,
    measurements?.let { MeasurementsDto(it.neckCm, it.waistCm, it.hipCm) },
)

internal fun ProfileDto.toDomain() = UserProfile(
    sex, LocalDate.parse(birthDate), weightKg, heightCm, experience, goal, activity, trainingDaysPerWeek, bodyFatPercent,
    measurements?.let { BodyMeasurements(it.neckCm, it.waistCm, it.hipCm) },
)

internal fun GeoPoint.toDto() = GeoPointDto(latitude, longitude)

internal fun GeoPointDto.toDomain() = GeoPoint(latitude, longitude)

internal fun Exercise.toDto() = ExerciseDto(
    id, name, mechanic, equipment, loadType, stimulus, bodyweightFraction, standard?.toDto(), minExperience,
)

internal fun ExerciseDto.toDomain() = Exercise(
    id = id,
    name = name,
    mechanic = mechanic,
    equipment = equipment,
    loadType = loadType,
    stimulus = stimulus,
    bodyweightFraction = bodyweightFraction,
    standard = standard?.toDomain(),
    minExperience = minExperience,
    isCustom = true,
)

internal fun Routine.toDto() = RoutineDto(
    id = id,
    name = name,
    exercises = exercises.map { it.toDto() },
)

private fun RoutineExercise.toDto() =
    RoutineExerciseDto(exerciseId, sets, target.range.first, target.range.last, target.rir, restSeconds, weightKg, tempo?.toString(), superset)

internal fun RoutineDto.toDomain() = Routine(
    name = name,
    exercises = exercises.map { it.toDomain() },
    id = id,
)

private fun RoutineExerciseDto.toDomain() = RoutineExercise(
    exerciseId = exerciseId,
    sets = sets,
    target = SetTarget(targetMin..targetMax, targetRir),
    restSeconds = restSeconds,
    weightKg = weightKg,
    tempo = tempo?.let { requireNotNull(Tempo.parse(it)) { "invalid tempo: $it" } },
    superset = superset,
)

internal fun CheckIn.toDto() = CheckInDto(
    id, point.latitude, point.longitude, accuracyMeters, capturedAt.toEpochMilli(), photoFileName,
)

internal fun CheckInDto.toDomain() = CheckIn(
    GeoPoint(latitude, longitude), accuracyMeters, Instant.ofEpochMilli(capturedAt), photoFileName, id,
)

internal fun WorkoutSession.toDto() = SessionDto(
    id, startedAt.toEpochMilli(), endedAt?.toEpochMilli(), checkInId, title, exercises.map { it.toDto() },
)

internal fun SessionDto.toDomain() = WorkoutSession(
    id, Instant.ofEpochMilli(startedAt), endedAt?.let(Instant::ofEpochMilli), checkInId, title, exercises.map { it.toDomain() },
)

internal fun PerformedSet.toDto() = SetDto(
    sessionId, exerciseId, completedAt.toEpochMilli(), bodyWeightKg, weightKg, reps, durationSeconds, rir,
)

internal fun SetDto.toDomain() = PerformedSet(
    sessionId, exerciseId, Instant.ofEpochMilli(completedAt), bodyWeightKg, rir, weightKg, reps, durationSeconds,
)

internal fun BaselineMark.toDto() =
    MarkDto(exerciseId, recordedAt.toEpochMilli(), weightKg, reps, durationSeconds, variant)

internal fun MarkDto.toDomain() =
    BaselineMark(exerciseId, Instant.ofEpochMilli(recordedAt), weightKg, reps, durationSeconds, variant)

internal fun OccupancyReport.toDto() = OccupancyDto(gymId, dayOfWeek, hour, level, reportedAt.toEpochMilli())

internal fun OccupancyDto.toDomain() = OccupancyReport(gymId, dayOfWeek, hour, level, Instant.ofEpochMilli(reportedAt))

internal fun CoachSettings.toDto() = CoachDto(discomfort, sessionMinutes)

internal fun CoachDto.toDomain() = CoachSettings(discomfort, sessionMinutes)

private fun Nutrients.toDto() = NutrientsDto(kcal, protein, carbs, fat, fiber)

private fun NutrientsDto.toDomain() = Nutrients(kcal, protein, carbs, fat, fiber)

internal fun Food.toDto() = FoodDto(id, name, per100g.toDto(), portionGrams, portionLabel)

internal fun FoodDto.toDomain() = Food(id, name, per100g.toDomain(), portionGrams, portionLabel, isCustom = true)

internal fun SavedMeal.toDto() = MealDto(name, items.map { MealItemDto(it.foodId, it.grams) })

internal fun MealDto.toDomain() = SavedMeal(name, items.map { MealItem(it.foodId, it.grams) })

internal fun FoodEntry.toDto() =
    FoodEntryDto(date.toString(), slot, name, grams, nutrients.toDto(), loggedAt.toEpochMilli(), foodId)

internal fun FoodEntryDto.toDomain() = FoodEntry(
    LocalDate.parse(date), slot, name, grams, nutrients.toDomain(), Instant.ofEpochMilli(loggedAt), foodId,
)

internal fun WaterEntry.toDto() = WaterDto(date.toString(), milliliters, loggedAt.toEpochMilli())

internal fun WaterDto.toDomain() = WaterEntry(LocalDate.parse(date), milliliters, Instant.ofEpochMilli(loggedAt))
