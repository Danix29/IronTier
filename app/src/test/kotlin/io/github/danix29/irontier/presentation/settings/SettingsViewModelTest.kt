package io.github.danix29.irontier.presentation.settings

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.danix29.irontier.R
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.domain.FakeRestTimer
import io.github.danix29.irontier.domain.backup.BackupSummary
import io.github.danix29.irontier.domain.backup.ImportResult
import io.github.danix29.irontier.domain.repository.BackupRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.session.RestTimer
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.GhostWorkout
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.presentation.social.FakeSocial
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class SettingsViewModelTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var gym: GymRepository
    @Inject lateinit var backup: BackupRepository
    @Inject lateinit var profiles: ProfileRepository
    @Inject lateinit var workouts: WorkoutRepository

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val timer = FakeRestTimer(clock)
    private val viewModel by lazy { SettingsViewModel(context, settings, gym, backup, timer, social, social, clock) }
    private val social = FakeSocial()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        hilt.inject()
    }

    @After
    fun resetMain() = Dispatchers.resetMain()

    /** A message that never comes fails the test instead of hanging it. */
    private suspend fun SettingsViewModel.nextMessage() = withTimeout(10_000) { messages.first() }

    private suspend fun trainOnce() {
        profiles.save(PROFILE)
        workouts.add(listOf(performedSet(workouts.startSession(NOW, null, WORKOUT))))
    }

    @Test
    fun `a backup is written to the chosen file and restored from it`() = runBlocking {
        trainOnce()
        val file = File(context.cacheDir, viewModel.fileName("json"))
        viewModel.exportBackup(Uri.fromFile(file))
        assertEquals(FileMessage(R.string.export_done, 1), viewModel.nextMessage())

        profiles.save(PROFILE.copy(weightKg = 90.0))
        timer.start(Duration.ofMinutes(2))
        viewModel.importBackup(Uri.fromFile(file))

        assertEquals(FileMessage(R.string.import_done, 1), viewModel.nextMessage())
        assertEquals(PROFILE, profiles.profile.first())
        assertNull("the rest belonged to the replaced session", timer.rest.value)
    }

    @Test
    fun `the sets are exported as csv`() = runBlocking {
        trainOnce()
        val file = File(context.cacheDir, viewModel.fileName("csv"))
        viewModel.exportCsv(Uri.fromFile(file))

        assertEquals(FileMessage(R.string.export_done, 1), viewModel.nextMessage())
        assertEquals(2, file.readLines().size)
    }

    @Test
    fun `a file that is not a backup changes nothing`() = runBlocking {
        profiles.save(PROFILE)
        val file = File(context.cacheDir, "photo.jpg").apply { writeText("not json") }
        viewModel.importBackup(Uri.fromFile(file))

        assertEquals(R.string.import_invalid, viewModel.nextMessage().text)
        assertEquals(PROFILE, profiles.profile.first())
    }

    @Test
    fun `a file that cannot be opened is reported`() = runBlocking {
        val missing = Uri.fromFile(File(context.cacheDir, "missing/none.json"))
        viewModel.importBackup(missing)
        assertEquals(R.string.import_failed, viewModel.nextMessage().text)
        viewModel.exportBackup(missing)
        assertEquals(R.string.export_failed, viewModel.nextMessage().text)
    }

    /** Files belong to other apps, which may fail in any way. */
    @Test
    fun `whatever a file provider or the database throws is explained instead of closing the app`() = runBlocking {
        val uri = Uri.parse("content://strange/file")
        listOf(UnsupportedOperationException(), IllegalArgumentException(), IllegalStateException(), SecurityException()).forEach { error ->
            shadowOf(context.contentResolver).registerOutputStreamSupplier(uri) { throw error }
            viewModel.exportBackup(uri)
            assertEquals(R.string.export_failed, viewModel.nextMessage().text)
        }

        val full = SettingsViewModel(context, settings, gym, StubBackup { throw SQLiteFullException() }, timer, social, social, clock)
        full.importBackup(emptyFile())
        assertEquals(R.string.import_failed, full.nextMessage().text)
        assertFalse(full.isBusy.value)
    }

    @Test
    fun `a second file operation is ignored while the first one runs`() = runBlocking {
        val started = AtomicInteger()
        val finish = CompletableDeferred<Unit>()
        val slow = SettingsViewModel(
            context, settings, gym,
            StubBackup {
                started.incrementAndGet()
                finish.await()
                ImportResult.Success(BackupSummary(0, 0, 0, 0, 7))
            },
            timer, social, social, clock,
        )

        slow.importBackup(emptyFile())
        assertTrue(slow.isBusy.value)
        slow.importBackup(emptyFile())
        finish.complete(Unit)

        assertEquals(FileMessage(R.string.import_done, 7), slow.nextMessage())
        assertEquals(1, started.get())
        withTimeout(10_000) { slow.isBusy.first { !it } }
        Unit
    }

    @Test
    fun `importing leaves the room and the ghost of the replaced session`() = runBlocking {
        social.open()
        social.rival.value = GhostRival("Ana", GhostWorkout("Torso", NOW, emptyList()))
        val restored = SettingsViewModel(
            context, settings, gym, StubBackup { ImportResult.Success(BackupSummary(0, 0, 0, 0, 0)) }, timer, social, social, clock,
        )

        restored.importBackup(emptyFile())
        restored.nextMessage()

        assertEquals(RoomState.Closed(), social.state.value)
        assertNull(social.rival.value)
    }

    private fun emptyFile() = Uri.fromFile(File(context.cacheDir, "empty.json").apply { writeText("") })

    private class StubBackup(private val result: suspend () -> ImportResult) : BackupRepository {
        override suspend fun export(output: OutputStream) = throw UnsupportedOperationException()
        override suspend fun exportCsv(output: OutputStream) = throw UnsupportedOperationException()
        override suspend fun exportDiaryCsv(output: OutputStream) = throw UnsupportedOperationException()
        override suspend fun import(input: InputStream) = result()
    }

    @Test
    fun `file names carry the date`() {
        assertTrue(viewModel.fileName("csv"), Regex("irontier-2026-12-2[89]\\.csv").matches(viewModel.fileName("csv")))
    }

    /** Without a profile the app goes to the first screen at once, which ends this one. */
    @Test
    fun `importing cleans what belonged to the previous data although the screen closes meanwhile`() = runBlocking {
        val stopped = CompletableDeferred<Unit>()
        val slowTimer = object : RestTimer by timer {
            override suspend fun stop() {
                yield()
                stopped.complete(Unit)
            }
        }
        lateinit var closing: SettingsViewModel
        val import = StubBackup {
            closing.viewModelScope.cancel()
            ImportResult.Success(BackupSummary(0, 0, 0, 0, 7))
        }
        closing = SettingsViewModel(context, settings, gym, import, slowTimer, social, social, clock)

        closing.importBackup(emptyFile())

        withTimeout(5_000) { stopped.await() }
    }
}
