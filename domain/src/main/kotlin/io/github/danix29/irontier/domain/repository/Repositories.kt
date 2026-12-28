package io.github.danix29.irontier.domain.repository

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    /** Emits null until the user completes their profile. */
    val profile: Flow<UserProfile?>

    suspend fun save(profile: UserProfile)
}

interface ExerciseRepository {
    val exercises: Flow<List<Exercise>>

    suspend fun save(exercise: Exercise)

    suspend fun delete(id: String)
}

interface WorkoutRepository {
    fun setsSince(since: Instant): Flow<List<PerformedSet>>

    suspend fun add(sets: List<PerformedSet>)
}
