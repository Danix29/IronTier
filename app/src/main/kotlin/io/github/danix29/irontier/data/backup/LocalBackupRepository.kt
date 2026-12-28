package io.github.danix29.irontier.data.backup

import android.util.Log
import androidx.room.withTransaction
import io.github.danix29.irontier.data.local.AppDatabase
import io.github.danix29.irontier.data.local.toDomain
import io.github.danix29.irontier.data.local.toEntity
import io.github.danix29.irontier.data.local.toExerciseEntities
import io.github.danix29.irontier.data.local.toSessionEntities
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.domain.backup.BackupSummary
import io.github.danix29.irontier.domain.backup.ImportResult
import io.github.danix29.irontier.domain.repository.BackupRepository
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class LocalBackupRepository(
    private val database: AppDatabase,
    private val preferences: UserPreferencesStore,
    private val clock: Clock,
    private val ioDispatcher: CoroutineDispatcher,
    private val maxFileBytes: Int = DEFAULT_MAX_FILE_BYTES,
) : BackupRepository {
    override suspend fun export(output: OutputStream): BackupSummary = withContext(ioDispatcher) {
        val snapshot = readSnapshot()
        output.write(BackupCodec.encode(snapshot, clock.instant()).encodeToByteArray())
        output.flush()
        snapshot.summary
    }

    override suspend fun exportCsv(output: OutputStream): Int = withContext(ioDispatcher) {
        val exercises = database.exercises().getAll().associate { it.id to it.toDomain() }
        val sets = database.workouts().getSets().map { it.toDomain() }
        output.write(SetCsv.encode(sets, exercises).encodeToByteArray())
        output.flush()
        sets.size
    }

    override suspend fun import(input: InputStream): ImportResult = withContext(ioDispatcher) {
        val content = input.readAtMost(maxFileBytes)
            ?: return@withContext ImportResult.InvalidFile("larger than $maxFileBytes bytes")
        try {
            val snapshot = BackupCodec.decode(content.decodeToString())
            replaceEverythingWith(snapshot)
            ImportResult.Success(snapshot.summary)
        } catch (error: UnsupportedBackupVersionException) {
            ImportResult.UnsupportedVersion(error.version)
        } catch (error: InvalidBackupException) {
            Log.w(TAG, "backup rejected: ${error.message}")
            ImportResult.InvalidFile(error.message.orEmpty())
        }
    }

    /** In one transaction, so a set recorded meanwhile cannot leave the snapshot inconsistent. */
    private suspend fun readSnapshot(): BackupSnapshot = database.withTransaction {
        BackupSnapshot(
            profile = preferences.profile.first(),
            usualGym = preferences.usualGym.first(),
            customExercises = database.exercises().getCustom().map { it.toDomain() },
            routines = database.routines().getAll().map { it.toDomain() },
            checkIns = database.checkIns().getAll().map { it.toDomain() },
            sessions = database.workouts().getSessions().map { it.toDomain() },
            sets = database.workouts().getSets().map { it.toDomain() },
        )
    }

    /** Preferences go last: if that write fails, the database rolls back too. */
    private suspend fun replaceEverythingWith(snapshot: BackupSnapshot) = database.withTransaction {
        database.workouts().deleteAllSessions()
        database.checkIns().deleteAll()
        database.routines().deleteAll()
        database.exercises().deleteAllCustom()

        database.exercises().insertAll(snapshot.customExercises.map { it.toEntity() })
        snapshot.routines.forEach { database.routines().create(it.toEntity(), it.toExerciseEntities()) }
        database.checkIns().insertAll(snapshot.checkIns.map { it.toEntity() })
        database.workouts().insertSessions(snapshot.sessions.map { it.toEntity() })
        database.workouts().insertSessionExercises(
            snapshot.sessions.flatMap { it.exercises.toSessionEntities(it.id) },
        )
        database.workouts().insertSets(snapshot.sets.map { it.toEntity() })

        preferences.replaceAll(snapshot.profile, snapshot.usualGym)
    }

    /** Null when there is more than [limit] bytes: the user may pick any file, even a huge video. */
    private fun InputStream.readAtMost(limit: Int): ByteArray? {
        val content = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = read(buffer)
            if (count < 0) return content.toByteArray()
            if (content.size() + count > limit) return null
            content.write(buffer, 0, count)
        }
    }

    private companion object {
        const val TAG = "LocalBackupRepository"
        const val DEFAULT_MAX_FILE_BYTES = 64 * 1024 * 1024
    }
}
