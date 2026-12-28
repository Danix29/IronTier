package io.github.danix29.irontier.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.StrengthStandard
import java.time.Instant

@Entity(tableName = "exercises")
internal data class ExerciseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mechanic: Mechanic,
    val equipment: Equipment,
    @ColumnInfo(name = "load_type") val loadType: LoadType,
    val stimulus: Map<MuscleGroup, Double>,
    @ColumnInfo(name = "bodyweight_fraction") val bodyweightFraction: Double,
    val standard: StrengthStandard?,
    @ColumnInfo(name = "min_experience") val minExperience: ExperienceLevel,
    @ColumnInfo(name = "is_custom") val isCustom: Boolean,
)

@Entity(tableName = "mobility_drills")
internal data class MobilityDrillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val prescription: String,
    val muscles: Set<MuscleGroup>,
)

@Entity(tableName = "check_ins", indices = [Index("captured_at")])
internal data class CheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "accuracy_meters") val accuracyMeters: Double,
    @ColumnInfo(name = "captured_at") val capturedAt: Instant,
    @ColumnInfo(name = "photo_file_name") val photoFileName: String,
)

@Entity(
    tableName = "workout_sessions",
    foreignKeys = [
        ForeignKey(
            entity = CheckInEntity::class,
            parentColumns = ["id"],
            childColumns = ["check_in_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("check_in_id"), Index("ended_at", "started_at")],
)
internal data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    @ColumnInfo(name = "started_at") val startedAt: Instant,
    @ColumnInfo(name = "ended_at") val endedAt: Instant?,
    @ColumnInfo(name = "check_in_id") val checkInId: Long?,
    @ColumnInfo(defaultValue = "") val title: String,
)

/** Plan of a session. exercise_id has no foreign key, for the same reason as in performed_sets. */
@Entity(
    tableName = "session_exercises",
    primaryKeys = ["session_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class SessionExerciseEntity(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    val position: Int,
    @Embedded val planned: PlannedExerciseColumns,
)

/** Columns shared by the plan of a routine and the plan of a session. */
internal data class PlannedExerciseColumns(
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    val sets: Int,
    @ColumnInfo(name = "target_min") val targetMin: Int,
    @ColumnInfo(name = "target_max") val targetMax: Int,
    @ColumnInfo(name = "target_rir") val targetRir: Int,
    @ColumnInfo(name = "rest_seconds") val restSeconds: Int,
    @ColumnInfo(name = "weight_kg") val weightKg: Double?,
    val tempo: String?,
    val superset: Int?,
)

internal data class SessionWithExercises(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id") val exercises: List<SessionExerciseEntity>,
)

/** exercise_id has no foreign key on purpose: deleting a custom exercise must not erase training history. */
@Entity(
    tableName = "performed_sets",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("session_id"), Index("completed_at"), Index("exercise_id", "completed_at")],
)
internal data class PerformedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "exercise_id") val exerciseId: String,
    @ColumnInfo(name = "completed_at") val completedAt: Instant,
    @ColumnInfo(name = "body_weight_kg") val bodyWeightKg: Double,
    @ColumnInfo(name = "weight_kg") val weightKg: Double,
    val reps: Int,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int,
    val rir: Int,
)

@Entity(tableName = "routines")
internal data class RoutineEntity(@PrimaryKey(autoGenerate = true) val id: Long, val name: String)

@Entity(
    tableName = "routine_exercises",
    primaryKeys = ["routine_id", "position"],
    foreignKeys = [
        ForeignKey(
            entity = RoutineEntity::class,
            parentColumns = ["id"],
            childColumns = ["routine_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exercise_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("exercise_id")],
)
internal data class RoutineExerciseEntity(
    @ColumnInfo(name = "routine_id") val routineId: Long,
    val position: Int,
    @Embedded val planned: PlannedExerciseColumns,
)

internal data class RoutineWithExercises(
    @Embedded val routine: RoutineEntity,
    @Relation(parentColumn = "id", entityColumn = "routine_id") val exercises: List<RoutineExerciseEntity>,
)

internal data class FinishedSessionRow(
    @Embedded val session: WorkoutSessionEntity,
    @Relation(parentColumn = "id", entityColumn = "session_id") val sets: List<PerformedSetEntity>,
    @Relation(parentColumn = "check_in_id", entityColumn = "id") val checkIn: CheckInEntity?,
)

/** Last answer of the server for each view, so that they work offline and an unchanged one is not downloaded again. */
@Entity(tableName = "social_cache")
internal data class SocialCacheEntity(@PrimaryKey val key: String, val etag: String?, val body: String)

/** Finished sessions that have not reached the server yet. */
@Entity(
    tableName = "social_outbox",
    foreignKeys = [
        ForeignKey(
            entity = WorkoutSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class SocialOutboxEntity(@PrimaryKey @ColumnInfo(name = "session_id") val sessionId: Long)
