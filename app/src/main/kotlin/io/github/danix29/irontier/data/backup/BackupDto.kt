package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.serialization.StrengthStandardDto
import io.github.danix29.irontier.data.serialization.toDomain
import io.github.danix29.irontier.data.serialization.toDto
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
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
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/**
 * File format, kept apart from the database so each can change on its own.
 * Fields have no defaults: a missing one means a damaged file. Instants are epoch milliseconds.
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
)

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
)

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
internal data class SessionDto(val id: Long, val startedAt: Long, val endedAt: Long?, val checkInId: Long?)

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
    sex, birthDate.toString(), weightKg, heightCm, experience, goal, activity, trainingDaysPerWeek,
)

internal fun ProfileDto.toDomain() = UserProfile(
    sex, LocalDate.parse(birthDate), weightKg, heightCm, experience, goal, activity, trainingDaysPerWeek,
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
    exercises = exercises.map {
        RoutineExerciseDto(it.exerciseId, it.sets, it.target.range.first, it.target.range.last, it.target.rir, it.restSeconds)
    },
)

internal fun RoutineDto.toDomain() = Routine(
    name = name,
    exercises = exercises.map {
        RoutineExercise(it.exerciseId, it.sets, SetTarget(it.targetMin..it.targetMax, it.targetRir), it.restSeconds)
    },
    id = id,
)

internal fun CheckIn.toDto() = CheckInDto(
    id, point.latitude, point.longitude, accuracyMeters, capturedAt.toEpochMilli(), photoFileName,
)

internal fun CheckInDto.toDomain() = CheckIn(
    GeoPoint(latitude, longitude), accuracyMeters, Instant.ofEpochMilli(capturedAt), photoFileName, id,
)

internal fun WorkoutSession.toDto() = SessionDto(id, startedAt.toEpochMilli(), endedAt?.toEpochMilli(), checkInId)

internal fun SessionDto.toDomain() = WorkoutSession(
    id, Instant.ofEpochMilli(startedAt), endedAt?.let(Instant::ofEpochMilli), checkInId,
)

internal fun PerformedSet.toDto() = SetDto(
    sessionId, exerciseId, completedAt.toEpochMilli(), bodyWeightKg, weightKg, reps, durationSeconds, rir,
)

internal fun SetDto.toDomain() = PerformedSet(
    sessionId, exerciseId, Instant.ofEpochMilli(completedAt), bodyWeightKg, rir, weightKg, reps, durationSeconds,
)
