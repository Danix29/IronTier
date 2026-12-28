package io.github.danix29.irontier.presentation.settings

import android.content.Context
import android.net.Uri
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
import io.github.danix29.irontier.domain.repository.BackupRepository
import io.github.danix29.irontier.domain.repository.GymRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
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
    private val viewModel by lazy { SettingsViewModel(context, settings, gym, backup, timer, clock) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        hilt.inject()
    }

    @After
    fun resetMain() = Dispatchers.resetMain()

    private suspend fun trainOnce() {
        profiles.save(PROFILE)
        workouts.add(listOf(performedSet(workouts.startSession(NOW, null, WORKOUT))))
    }

    @Test
    fun `a backup is written to the chosen file and restored from it`() = runBlocking {
        trainOnce()
        val file = File(context.cacheDir, viewModel.fileName("json"))
        viewModel.exportBackup(Uri.fromFile(file))
        assertEquals(FileMessage(R.string.export_done, 1), viewModel.messages.first())

        profiles.save(PROFILE.copy(weightKg = 90.0))
        timer.start(Duration.ofMinutes(2))
        viewModel.importBackup(Uri.fromFile(file))

        assertEquals(FileMessage(R.string.import_done, 1), viewModel.messages.first())
        assertEquals(PROFILE, profiles.profile.first())
        assertNull("the rest belonged to the replaced session", timer.rest.value)
    }

    @Test
    fun `the sets are exported as csv`() = runBlocking {
        trainOnce()
        val file = File(context.cacheDir, viewModel.fileName("csv"))
        viewModel.exportCsv(Uri.fromFile(file))

        assertEquals(FileMessage(R.string.export_done, 1), viewModel.messages.first())
        assertEquals(2, file.readLines().size)
    }

    @Test
    fun `a file that is not a backup changes nothing`() = runBlocking {
        profiles.save(PROFILE)
        val file = File(context.cacheDir, "photo.jpg").apply { writeText("not json") }
        viewModel.importBackup(Uri.fromFile(file))

        assertEquals(R.string.import_invalid, viewModel.messages.first().text)
        assertEquals(PROFILE, profiles.profile.first())
    }

    @Test
    fun `a file that cannot be opened is reported`() = runBlocking {
        val missing = Uri.fromFile(File(context.cacheDir, "missing/none.json"))
        viewModel.importBackup(missing)
        assertEquals(R.string.import_failed, viewModel.messages.first().text)
        viewModel.exportBackup(missing)
        assertEquals(R.string.export_failed, viewModel.messages.first().text)
    }

    @Test
    fun `file names carry the date`() {
        assertTrue(viewModel.fileName("csv"), Regex("irontier-2026-12-2[89]\\.csv").matches(viewModel.fileName("csv")))
    }
}
