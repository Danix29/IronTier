package io.github.danix29.irontier.data.backup

import android.util.Log
import androidx.room.withTransaction
import io.github.danix29.irontier.data.local.AppDatabase
import io.github.danix29.irontier.data.local.PhotoStore
import io.github.danix29.irontier.data.local.toDomain
import io.github.danix29.irontier.data.local.toEntity
import io.github.danix29.irontier.data.local.toExerciseEntities
import io.github.danix29.irontier.data.local.toItemEntities
import io.github.danix29.irontier.data.local.toSessionEntities
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.social.SENT_SUMMARY
import io.github.danix29.irontier.domain.backup.BackupSummary
import io.github.danix29.irontier.domain.backup.ImportResult
import io.github.danix29.irontier.domain.repository.BackupRepository
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.Writer
import java.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class LocalBackupRepository(
    private val database: AppDatabase,
    private val preferences: UserPreferencesStore,
    private val photos: PhotoStore,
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
        val (sets, names) = database.withTransaction {
            database.workouts().getSets() to database.exercises().getAll().associate { it.id to it.name }
        }
        output.writeText { writer -> SetCsv.write(writer, sets.asSequence().map { it.toDomain() }, names) }
        sets.size
    }

    override suspend fun exportDiaryCsv(output: OutputStream): Int = withContext(ioDispatcher) {
        val (entries, water) = database.withTransaction { database.diary().getEntries() to database.diary().getWater() }
        output.writeText { writer ->
            DiaryCsv.write(writer, entries.asSequence().map { it.toDomain() }, water.asSequence().map { it.toDomain() })
        }
        entries.size + water.size
    }

    override suspend fun import(input: InputStream): ImportResult = withContext(ioDispatcher) {
        val content = input.readAtMost(maxFileBytes)
            ?: return@withContext ImportResult.InvalidFile("larger than $maxFileBytes bytes")
        try {
            val snapshot = BackupCodec.decode(content.decodeToString())
            val oldPhotos = photos.names()
            replaceEverythingWith(snapshot)
            (oldPhotos - snapshot.checkIns.mapTo(mutableSetOf()) { it.photoFileName }).forEach(photos::delete)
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
            marks = database.baselines().getAll().map { it.toDomain() },
            gyms = database.gyms().getAll().mapNotNull { it.toDomain() },
            activeGymId = preferences.activeGymId.first(),
            occupancy = database.gyms().getReports().map { it.toDomain() },
            coach = preferences.coachSettings.first(),
            customFoods = database.foods().getCustom().map { it.toDomain() },
            // Nothing refers to these rows, so their identifiers stay behind.
            meals = database.diary().getMeals().filter { it.items.isNotEmpty() }.map { it.toDomain().copy(id = 0) },
            foodEntries = database.diary().getEntries().map { it.toDomain().copy(id = 0) },
            water = database.diary().getWater().map { it.toDomain().copy(id = 0) },
            waterAdjustmentMl = preferences.waterAdjustmentMl.first(),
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

        replaceCoachData(snapshot)
        database.social().remove(SENT_SUMMARY) // It described the replaced data.

        preferences.replaceAll(
            snapshot.profile, snapshot.usualGym, snapshot.coach, snapshot.activeGymId, snapshot.waterAdjustmentMl,
        )
    }

    private suspend fun replaceCoachData(snapshot: BackupSnapshot) {
        database.baselines().deleteAll()
        database.gyms().deleteAll()
        database.gyms().deleteAllReports()
        database.diary().deleteAllMeals()
        database.diary().deleteAllEntries()
        database.diary().deleteAllWater()
        database.foods().deleteAllCustom()

        database.baselines().save(snapshot.marks.map { it.toEntity() })
        database.gyms().save(snapshot.gyms.map { it.toEntity() })
        database.gyms().insertReports(snapshot.occupancy.map { it.toEntity() })
        database.foods().insertAll(snapshot.customFoods.map { it.toEntity() })
        snapshot.meals.forEach { database.diary().saveMeal(it.toEntity(), it.toItemEntities()) }
        database.diary().insertEntries(snapshot.foodEntries.map { it.toEntity() })
        database.diary().insertWater(snapshot.water.map { it.toEntity() })
    }

    /** Row by row and after the transaction: the file may be in a slow cloud, and the database cannot wait for it. */
    private fun OutputStream.writeText(write: (Writer) -> Unit) = bufferedWriter().let {
        write(it)
        it.flush()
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
