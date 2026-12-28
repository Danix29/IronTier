package io.github.danix29.irontier.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PHOTO
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.data.inMemoryDatabase
import io.github.danix29.irontier.data.local.AppDatabase
import io.github.danix29.irontier.data.local.PhotoStore
import io.github.danix29.irontier.data.local.SocialCacheEntity
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.data.repository.RoomCheckInRepository
import io.github.danix29.irontier.data.repository.RoomExerciseRepository
import io.github.danix29.irontier.data.repository.RoomRoutineRepository
import io.github.danix29.irontier.data.repository.RoomWorkoutRepository
import io.github.danix29.irontier.domain.backup.BackupSummary
import io.github.danix29.irontier.domain.backup.ImportResult
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.routine.Routine
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalBackupRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val golden = checkNotNull(javaClass.getResource("/backup-v1.json")).readBytes()
    private val databases = mutableListOf<AppDatabase>()

    private inner class Device(name: String, maxFileBytes: Int = 1_000_000) {
        val database = inMemoryDatabase().also { databases += it }
        val preferences = UserPreferencesStore(dataStoreIn(File(folder.root, name).apply { mkdirs() }))
        val photos = PhotoStore(File(folder.root, "photos-$name"))
        val backup = LocalBackupRepository(
            database, preferences, photos, Clock.fixed(NOW, ZoneOffset.UTC), Dispatchers.IO, maxFileBytes,
        )
        val exercises = RoomExerciseRepository(database.exercises())
        val routines = RoomRoutineRepository(database.routines())
        val workouts = RoomWorkoutRepository(database.workouts())
        val checkIns = RoomCheckInRepository(database.checkIns(), photos)

        suspend fun import(content: ByteArray) = backup.import(ByteArrayInputStream(content))

        suspend fun export(): ByteArray = ByteArrayOutputStream().also { backup.export(it) }.toByteArray()
    }

    @After
    fun close() = databases.forEach { it.close() }

    @Test
    fun `importing restores everything`() = runTest {
        val device = Device("a")

        assertEquals(ImportResult.Success(BackupSummary(1, 1, 1, 1, 1)), device.import(golden))

        assertEquals(PROFILE, device.preferences.profile.first())
        assertEquals(GYM, device.preferences.usualGym.first())
        assertEquals((ExerciseCatalog.exercises + CUSTOM_EXERCISE).toSet(), device.exercises.exercises.first().toSet())
        assertEquals(SNAPSHOT.routines, device.routines.routines.first())
        assertEquals(SNAPSHOT.checkIns, device.checkIns.checkIns.first())
        assertEquals(SNAPSHOT.sets, device.workouts.setsSince(NOW).first())
    }

    @Test
    fun `a backup moves all data to another device`() = runTest {
        val source = Device("source").also { it.import(golden) }
        val target = Device("target")

        target.import(source.export())

        assertEquals(source.export().decodeToString(), target.export().decodeToString())
        assertEquals(SNAPSHOT, BackupCodec.decode(target.export().decodeToString()))
    }

    @Test
    fun `marks, gyms and nutrition travel too`() = runTest {
        val content = BackupCodec.encode(FULL_SNAPSHOT, NOW).encodeToByteArray()
        val source = Device("source").also { it.import(content) }
        val target = Device("target").also { it.import(content) }

        target.import(source.export())

        assertEquals(FULL_SNAPSHOT, BackupCodec.decode(target.export().decodeToString()))
    }

    @Test
    fun `a backup of version 1 leaves nothing of the previous nutrition`() = runTest {
        val device = Device("a").also { it.import(BackupCodec.encode(FULL_SNAPSHOT, NOW).encodeToByteArray()) }

        device.import(golden)

        assertEquals(SNAPSHOT, BackupCodec.decode(device.export().decodeToString()))
    }

    @Test
    fun `the diary CSV has one row per record`() = runTest {
        val device = Device("a").also { it.import(BackupCodec.encode(FULL_SNAPSHOT, NOW).encodeToByteArray()) }
        val output = ByteArrayOutputStream()

        assertEquals(2, device.backup.exportDiaryCsv(output))
        assertEquals(
            "date,logged_at,meal,food,grams,kcal,protein_g,carbs_g,fat_g,fiber_g,water_ml\r\n" +
                "2026-12-28,2026-12-28T12:00:00Z,SNACK,Bizcocho de la abuela,80.0,304.0,5.6,40.0,12.8,1.2,\r\n" +
                "2026-12-28,2026-12-28T12:00:00Z,,,,,,,,,500\r\n",
            output.toByteArray().decodeToString(),
        )
    }

    @Test
    fun `importing twice does not duplicate anything`() = runTest {
        val device = Device("a")
        device.import(golden)
        device.import(golden)

        assertEquals(SNAPSHOT, BackupCodec.decode(device.export().decodeToString()))
    }

    @Test
    fun `importing replaces previous data`() = runTest {
        val device = Device("a")
        device.routines.save(Routine("Antigua", emptyList()))
        device.exercises.save(CUSTOM_EXERCISE.copy(id = "custom_old", name = "Antiguo"))

        device.import(golden)

        assertEquals(listOf("Brazo"), device.routines.routines.first().map { it.name })
        assertEquals(listOf("custom_1"), device.exercises.exercises.first().filter { it.isCustom }.map { it.id })
    }

    @Test
    fun `an invalid file changes nothing`() = runTest {
        val device = Device("a").also { it.import(golden) }
        val broken = golden.decodeToString().replace("\"sessionId\": 7", "\"sessionId\": 8").encodeToByteArray()

        assertTrue(device.import(broken) is ImportResult.InvalidFile)
        assertTrue(device.import("no es json".encodeToByteArray()) is ImportResult.InvalidFile)

        assertEquals(SNAPSHOT, BackupCodec.decode(device.export().decodeToString()))
    }

    @Test
    fun `the database rolls back if preferences cannot be written`() = runTest {
        val device = Device("a").also { it.import(golden) }
        val fullDisk = object : DataStore<Preferences> {
            override val data = flowOf(emptyPreferences())

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                throw IOException("disk full")
        }
        val failing = LocalBackupRepository(
            device.database, UserPreferencesStore(fullDisk), device.photos, Clock.fixed(NOW, ZoneOffset.UTC), Dispatchers.IO,
        )
        val empty = BackupSnapshot(null, null, emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
        val content = BackupCodec.encode(empty, NOW).encodeToByteArray()

        assertTrue(runCatching { failing.import(ByteArrayInputStream(content)) }.exceptionOrNull() is IOException)

        assertEquals(SNAPSHOT, BackupCodec.decode(device.export().decodeToString()))
    }

    @Test
    fun `the photos nobody refers to go with the data they belonged to`() = runTest {
        val device = Device("a").also { it.import(golden) }
        val kept = device.checkIns.checkIns.first().single()
        device.checkIns.photoOf(kept).apply { parentFile!!.mkdirs() }.writeBytes(PHOTO)
        val content = device.export()
        device.checkIns.add(FIX, PHOTO)
        val later = device.checkIns.checkIns.first().single { it.photoFileName != kept.photoFileName }
        assertTrue(device.checkIns.photoOf(later).exists())

        assertTrue(device.import("no es json".encodeToByteArray()) is ImportResult.InvalidFile)
        assertTrue("an invalid file changes nothing", device.checkIns.photoOf(later).exists())
        device.import(content)

        assertFalse(device.checkIns.photoOf(later).exists())
        assertTrue(device.checkIns.photoOf(kept).exists())
    }

    @Test
    fun `friends get the summary of the restored data although it was already sent`() = runTest {
        val device = Device("a")
        device.database.social().put(SocialCacheEntity("sent_summary", null, "{}"))

        device.import(golden)

        assertNull(device.database.social().get("sent_summary"))
    }

    @Test
    fun `a newer version is reported`() = runTest {
        val newer = golden.decodeToString().replace("\"version\": 1", "\"version\": 9").encodeToByteArray()

        assertEquals(ImportResult.UnsupportedVersion(9), Device("a").import(newer))
    }

    @Test
    fun `an oversized file is rejected before it fills the memory`() = runTest {
        assertTrue(Device("small", maxFileBytes = golden.size - 1).import(golden) is ImportResult.InvalidFile)
        assertTrue(Device("exact", maxFileBytes = golden.size).import(golden) is ImportResult.Success)
    }

    @Test
    fun `the session in progress travels with its plan`() = runTest {
        val source = Device("source")
        source.workouts.startSession(NOW, null, WORKOUT)
        val target = Device("target")

        target.import(source.export())

        assertEquals(source.workouts.activeSession.first(), target.workouts.activeSession.first())
        assertEquals(WORKOUT.exercises, target.workouts.activeSession.first()!!.exercises)
    }

    @Test
    fun `the CSV has one row per set`() = runTest {
        val device = Device("a").also { it.import(golden) }
        val output = ByteArrayOutputStream()

        assertEquals(1, device.backup.exportCsv(output))
        assertEquals(
            "completed_at,session_id,exercise_id,exercise,weight_kg,reps,duration_s,rir,body_weight_kg\r\n" +
                "2026-12-28T12:00:00Z,7,bench_press,Press de banca,42.5,8,0,2,61.5\r\n",
            output.toByteArray().decodeToString(),
        )
    }

    @Test
    fun `new records after an import do not reuse identifiers`() = runTest {
        val device = Device("a").also { it.import(golden) }

        assertTrue(device.workouts.startSession(NOW.plusSeconds(9_000), null, WORKOUT) > 7)
    }
}
