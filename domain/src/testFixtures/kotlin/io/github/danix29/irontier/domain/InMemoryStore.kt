package io.github.danix29.irontier.domain

import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.repository.CheckInRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.settings.TrainingSettings
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class InMemoryStore(
    profile: UserProfile?,
    exercises: Collection<Exercise>,
) : ProfileRepository,
    ExerciseRepository,
    WorkoutRepository,
    MobilityRepository,
    GymRepository,
    CheckInRepository,
    RoutineRepository,
    SettingsRepository {
    val sets = MutableStateFlow(emptyList<PerformedSet>())
    override val profile = MutableStateFlow(profile)
    override val exercises = MutableStateFlow(exercises.toList())
    override val drills = MutableStateFlow(MobilityCatalog.drills)
    override val activeSession = MutableStateFlow<WorkoutSession?>(null)
    override val usualGym = MutableStateFlow<GeoPoint?>(null)
    override val checkIns = MutableStateFlow(emptyList<CheckIn>())
    override val routines = MutableStateFlow(emptyList<Routine>())
    override val settings = MutableStateFlow(TrainingSettings())

    override suspend fun save(profile: UserProfile) {
        this.profile.value = profile
    }

    override suspend fun save(exercise: Exercise) {
        exercises.value += exercise
    }

    override suspend fun delete(id: String) {
        exercises.value = exercises.value.filter { it.id != id }
    }

    override fun setsSince(since: Instant): Flow<List<PerformedSet>> =
        sets.map { all -> all.filter { it.completedAt >= since } }

    val finished = MutableStateFlow(emptyList<WorkoutSession>())

    override val verifiedStarts: Flow<List<Instant>> =
        finished.map { sessions -> sessions.filter { it.checkInId != null }.map { it.startedAt } }

    override suspend fun setsOf(exerciseId: String): List<PerformedSet> = sets.value.filter { it.exerciseId == exerciseId }

    override suspend fun finishedSession(id: Long): FinishedSession? = finished.value.firstOrNull { it.id == id }?.let { session ->
        FinishedSession(session, sets.value.filter { it.sessionId == id }, checkIns.value.firstOrNull { it.id == session.checkInId })
    }

    override suspend fun add(sets: List<PerformedSet>) {
        this.sets.value += sets
    }

    override suspend fun deleteLastSet(sessionId: Long, exerciseId: String) {
        sets.value -= sets.value.last { it.sessionId == sessionId && it.exerciseId == exerciseId }
    }

    override suspend fun startSession(startedAt: Instant, checkInId: Long?, workout: Workout): Long {
        activeSession.value?.let { return it.id }
        activeSession.value = WorkoutSession(startedAt.epochSecond, startedAt, null, checkInId, workout.title, workout.exercises)
        return startedAt.epochSecond
    }

    override suspend fun updateExercises(sessionId: Long, exercises: List<RoutineExercise>) {
        activeSession.value = activeSession.value?.copy(exercises = exercises)
    }

    override suspend fun finishSession(id: Long, endedAt: Instant) {
        activeSession.value?.let { finished.value += it.copy(endedAt = endedAt) }
        activeSession.value = null
    }

    override suspend fun discardSession(id: Long) {
        activeSession.value = null
        sets.value = sets.value.filter { it.sessionId != id }
    }

    override suspend fun saveUsualGym(point: GeoPoint) {
        usualGym.value = point
    }

    override suspend fun clearUsualGym() {
        usualGym.value = null
    }

    override suspend fun add(fix: LocationFix, photo: ByteArray): Long {
        val id = checkIns.value.size + 1L
        checkIns.value += CheckIn(fix.point, fix.accuracyMeters, fix.capturedAt, "photo.webp", id)
        return id
    }

    override suspend fun delete(checkIn: CheckIn) {
        checkIns.value -= checkIn
    }

    override fun photoOf(checkIn: CheckIn) = File(checkIn.photoFileName)

    override suspend fun save(routine: Routine): Long {
        val id = if (routine.id == Routine.NEW_ID) (routines.value.maxOfOrNull { it.id } ?: 0) + 1 else routine.id
        routines.value = routines.value.filter { it.id != id } + routine.copy(id = id)
        return id
    }

    override suspend fun delete(id: Long) {
        routines.value = routines.value.filter { it.id != id }
    }

    override suspend fun save(settings: TrainingSettings) {
        this.settings.value = settings
    }
}
