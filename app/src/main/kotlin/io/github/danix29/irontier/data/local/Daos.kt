package io.github.danix29.irontier.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import java.time.Instant
import kotlinx.coroutines.flow.Flow

@Dao
internal abstract class ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY name")
    abstract fun observeAll(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE is_custom = 1 ORDER BY id")
    abstract suspend fun getCustom(): List<ExerciseEntity>

    @Query("SELECT is_custom FROM exercises WHERE id = :id")
    protected abstract suspend fun isCustom(id: String): Boolean?

    @Upsert
    protected abstract suspend fun upsert(exercise: ExerciseEntity)

    @Transaction
    open suspend fun saveCustom(exercise: ExerciseEntity) {
        require(exercise.isCustom && isCustom(exercise.id) != false) { "built-in exercises are read-only: ${exercise.id}" }
        upsert(exercise)
    }

    @Insert
    abstract suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Query("DELETE FROM exercises WHERE id = :id AND is_custom = 1")
    abstract suspend fun deleteCustom(id: String)

    @Query("DELETE FROM exercises WHERE is_custom = 1")
    abstract suspend fun deleteAllCustom()
}

@Dao
internal interface MobilityDao {
    @Query("SELECT * FROM mobility_drills ORDER BY id")
    fun observeAll(): Flow<List<MobilityDrillEntity>>
}

@Dao
internal abstract class RoutineDao {
    @Transaction
    @Query("SELECT * FROM routines ORDER BY name, id")
    abstract fun observeAll(): Flow<List<RoutineWithExercises>>

    @Transaction
    @Query("SELECT * FROM routines ORDER BY id")
    abstract suspend fun getAll(): List<RoutineWithExercises>

    @Insert
    protected abstract suspend fun insert(routine: RoutineEntity): Long

    @Query("UPDATE routines SET name = :name WHERE id = :id")
    protected abstract suspend fun rename(id: Long, name: String): Int

    @Insert
    protected abstract suspend fun insertExercises(exercises: List<RoutineExerciseEntity>)

    @Query("DELETE FROM routine_exercises WHERE routine_id = :routineId")
    protected abstract suspend fun deleteExercises(routineId: Long)

    /** Inserts with the given id; 0 lets the database choose it. */
    @Transaction
    open suspend fun create(routine: RoutineEntity, exercises: List<RoutineExerciseEntity>): Long {
        val id = insert(routine)
        insertExercises(exercises.map { it.copy(routineId = id) })
        return id
    }

    @Transaction
    open suspend fun replace(routine: RoutineEntity, exercises: List<RoutineExerciseEntity>) {
        require(rename(routine.id, routine.name) == 1) { "unknown routine ${routine.id}" }
        deleteExercises(routine.id)
        insertExercises(exercises)
    }

    @Query("DELETE FROM routines WHERE id = :id")
    abstract suspend fun delete(id: Long)

    @Query("DELETE FROM routines")
    abstract suspend fun deleteAll()
}

@Dao
internal abstract class WorkoutDao {
    @Query("SELECT * FROM workout_sessions WHERE ended_at IS NULL ORDER BY started_at DESC LIMIT 1")
    abstract fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT id FROM workout_sessions WHERE ended_at IS NULL ORDER BY started_at DESC LIMIT 1")
    protected abstract suspend fun activeSessionId(): Long?

    @Query("SELECT * FROM workout_sessions ORDER BY id")
    abstract suspend fun getSessions(): List<WorkoutSessionEntity>

    @Insert
    protected abstract suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert
    abstract suspend fun insertSessions(sessions: List<WorkoutSessionEntity>)

    @Transaction
    open suspend fun startSession(session: WorkoutSessionEntity): Long = activeSessionId() ?: insertSession(session)

    /** MAX protects against the clock moving backwards during the session. */
    @Query("UPDATE workout_sessions SET ended_at = MAX(started_at, :endedAt) WHERE id = :id AND ended_at IS NULL")
    abstract suspend fun finishSession(id: Long, endedAt: Instant)

    @Query("DELETE FROM workout_sessions")
    abstract suspend fun deleteAllSessions()

    @Query("SELECT * FROM performed_sets WHERE completed_at >= :since ORDER BY completed_at, id")
    abstract fun observeSetsSince(since: Instant): Flow<List<PerformedSetEntity>>

    @Query("SELECT * FROM performed_sets ORDER BY id")
    abstract suspend fun getSets(): List<PerformedSetEntity>

    @Insert
    abstract suspend fun insertSets(sets: List<PerformedSetEntity>)
}

@Dao
internal interface CheckInDao {
    @Query("SELECT * FROM check_ins ORDER BY captured_at DESC, id DESC")
    fun observeAll(): Flow<List<CheckInEntity>>

    @Query("SELECT * FROM check_ins ORDER BY id")
    suspend fun getAll(): List<CheckInEntity>

    @Insert
    suspend fun insert(checkIn: CheckInEntity): Long

    @Insert
    suspend fun insertAll(checkIns: List<CheckInEntity>)

    @Query("DELETE FROM check_ins")
    suspend fun deleteAll()
}
