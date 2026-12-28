package io.github.danix29.irontier.data.local

import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget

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
    PlannedExerciseColumns(exerciseId, sets, target.range.first, target.range.last, target.rir, restSeconds)

private fun PlannedExerciseColumns.toDomain() =
    RoutineExercise(exerciseId, sets, SetTarget(targetMin..targetMax, targetRir), restSeconds)
