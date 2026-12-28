package io.github.danix29.irontier.data.repository

import io.github.danix29.irontier.data.local.CheckInDao
import io.github.danix29.irontier.data.local.ExerciseDao
import io.github.danix29.irontier.data.local.MobilityDao
import io.github.danix29.irontier.data.local.RoutineDao
import io.github.danix29.irontier.data.local.WorkoutDao
import io.github.danix29.irontier.data.local.WorkoutSessionEntity
import io.github.danix29.irontier.data.local.toDomain
import io.github.danix29.irontier.data.local.toEntity
import io.github.danix29.irontier.data.local.toExerciseEntities
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.Routine
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class RoomExerciseRepository @Inject constructor(private val dao: ExerciseDao) : ExerciseRepository {
    override val exercises: Flow<List<Exercise>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(exercise: Exercise) = dao.saveCustom(exercise.toEntity())

    override suspend fun delete(id: String) = dao.deleteCustom(id)
}

internal class RoomMobilityRepository @Inject constructor(private val dao: MobilityDao) : MobilityRepository {
    override val drills: Flow<List<MobilityDrill>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }
}

internal class RoomRoutineRepository @Inject constructor(private val dao: RoutineDao) : RoutineRepository {
    override val routines: Flow<List<Routine>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun save(routine: Routine): Long {
        if (routine.id == Routine.NEW_ID) return dao.create(routine.toEntity(), routine.toExerciseEntities())
        dao.replace(routine.toEntity(), routine.toExerciseEntities())
        return routine.id
    }

    override suspend fun delete(id: Long) = dao.delete(id)
}

internal class RoomWorkoutRepository @Inject constructor(private val dao: WorkoutDao) : WorkoutRepository {
    override val activeSession: Flow<WorkoutSession?> =
        dao.observeActiveSession().distinctUntilChanged().map { it?.toDomain() }

    override fun setsSince(since: Instant): Flow<List<PerformedSet>> =
        dao.observeSetsSince(since).distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun startSession(startedAt: Instant, checkInId: Long?): Long =
        dao.startSession(WorkoutSessionEntity(id = 0, startedAt = startedAt, endedAt = null, checkInId = checkInId))

    override suspend fun finishSession(id: Long, endedAt: Instant) = dao.finishSession(id, endedAt)

    override suspend fun add(sets: List<PerformedSet>) = dao.insertSets(sets.map { it.toEntity() })
}

internal class RoomCheckInRepository @Inject constructor(private val dao: CheckInDao) : CheckInRepository {
    override val checkIns: Flow<List<CheckIn>> =
        dao.observeAll().distinctUntilChanged().map { rows -> rows.map { it.toDomain() } }

    override suspend fun add(checkIn: CheckIn): Long = dao.insert(checkIn.toEntity())
}
