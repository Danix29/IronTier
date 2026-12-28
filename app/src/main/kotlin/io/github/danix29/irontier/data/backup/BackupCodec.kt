package io.github.danix29.irontier.data.backup

import io.github.danix29.irontier.data.serialization.StorageJson
import io.github.danix29.irontier.domain.backup.BackupSummary
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.routine.Routine
import java.time.DateTimeException
import java.time.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

/** Everything the user owns, except photos. Built-in exercises are left out: every install has them. */
internal data class BackupSnapshot(
    val profile: UserProfile?,
    val usualGym: GeoPoint?,
    val customExercises: List<Exercise>,
    val routines: List<Routine>,
    val checkIns: List<CheckIn>,
    val sessions: List<WorkoutSession>,
    val sets: List<PerformedSet>,
) {
    val summary: BackupSummary
        get() = BackupSummary(customExercises.size, routines.size, checkIns.size, sessions.size, sets.size)
}

internal class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal class UnsupportedBackupVersionException(val version: Int) : Exception("unsupported backup version $version")

internal object BackupCodec {
    const val VERSION = 1
    private const val FORMAT = "irontier-backup"
    private val builtInExerciseIds = ExerciseCatalog.exercises.mapTo(mutableSetOf()) { it.id }

    fun encode(snapshot: BackupSnapshot, exportedAt: Instant): String = StorageJson.encodeToString(
        BackupDto(
            format = FORMAT,
            version = VERSION,
            exportedAt = exportedAt.toEpochMilli(),
            profile = snapshot.profile?.toDto(),
            usualGym = snapshot.usualGym?.toDto(),
            customExercises = snapshot.customExercises.map { it.toDto() },
            routines = snapshot.routines.map { it.toDto() },
            checkIns = snapshot.checkIns.map { it.toDto() },
            sessions = snapshot.sessions.map { it.toDto() },
            sets = snapshot.sets.map { it.toDto() },
        ),
    )

    /**
     * Checks the whole file, including references between records, before returning anything.
     *
     * @throws InvalidBackupException if the content is not a consistent backup.
     * @throws UnsupportedBackupVersionException if it was written by a newer app.
     */
    fun decode(json: String): BackupSnapshot = try {
        val root = StorageJson.parseToJsonElement(json) as? JsonObject
        checkHeader(root)
        StorageJson.decodeFromJsonElement<BackupDto>(root!!).toSnapshot().also(::checkReferences)
    } catch (error: IllegalArgumentException) { // Includes SerializationException and domain validation.
        throw InvalidBackupException("malformed content", error)
    } catch (error: DateTimeException) {
        throw InvalidBackupException("malformed date", error)
    }

    /** Runs before decoding the body, whose shape a newer version may have changed. */
    private fun checkHeader(root: JsonObject?) {
        val format = (root?.get("format") as? JsonPrimitive)?.contentOrNull
        val version = (root?.get("version") as? JsonPrimitive)?.intOrNull
        if (format != FORMAT || version == null || version < 1) throw InvalidBackupException("not an IronTier backup")
        if (version > VERSION) throw UnsupportedBackupVersionException(version)
    }

    private fun BackupDto.toSnapshot() = BackupSnapshot(
        profile = profile?.toDomain(),
        usualGym = usualGym?.toDomain(),
        customExercises = customExercises.map { it.toDomain() },
        routines = routines.map { it.toDomain() },
        checkIns = checkIns.map { it.toDomain() },
        sessions = sessions.map { it.toDomain() },
        sets = sets.map { it.toDomain() },
    )

    /** O(n). Sets may refer to deleted exercises, exactly as in the database. */
    private fun checkReferences(snapshot: BackupSnapshot) {
        val customIds = uniqueIds("exercise", snapshot.customExercises.map { it.id })
        val checkInIds = uniqueRowIds("check-in", snapshot.checkIns.map { it.id })
        val sessionIds = uniqueRowIds("session", snapshot.sessions.map { it.id })
        uniqueRowIds("routine", snapshot.routines.map { it.id })

        verify(customIds.none { it in builtInExerciseIds }) { "a custom exercise replaces a built-in one" }
        verify(snapshot.sessions.all { it.checkInId == null || it.checkInId in checkInIds }) { "missing check-in" }
        verify(snapshot.sessions.count { it.endedAt == null } <= 1) { "several sessions in progress" }
        verify(snapshot.sets.all { it.sessionId in sessionIds }) { "missing session" }
        verify(
            snapshot.routines.all { routine ->
                routine.exercises.all { it.exerciseId in builtInExerciseIds || it.exerciseId in customIds }
            },
        ) { "missing exercise" }
    }

    private fun uniqueRowIds(what: String, ids: List<Long>): Set<Long> {
        verify(ids.all { it > 0 }) { "invalid $what id" }
        return uniqueIds(what, ids)
    }

    private fun <T> uniqueIds(what: String, ids: List<T>): Set<T> {
        val unique = ids.toSet()
        verify(unique.size == ids.size) { "duplicated $what id" }
        return unique
    }

    private inline fun verify(condition: Boolean, message: () -> String) {
        if (!condition) throw InvalidBackupException(message())
    }
}
