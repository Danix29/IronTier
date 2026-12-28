package io.github.danix29.irontier.presentation.checkin

import androidx.lifecycle.SavedStateHandle
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.checkin.CheckInVerifier
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationOutcome
import io.github.danix29.irontier.domain.checkin.LocationProvider
import io.github.danix29.irontier.domain.checkin.PhotoCompressor
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.session.StartWorkout
import io.github.danix29.irontier.presentation.nav.PlanCodec
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs on Robolectric because navigation arguments are read through an Android bundle. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class CheckInViewModelTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)
    private var outcome: LocationOutcome = LocationOutcome.Found(FIX)
    private var photoFails = false
    private var locating = CompletableDeferred(Unit)
    private var fixes = 0

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel(vararg arguments: Pair<String, Any?>) = CheckInViewModel(
        savedState = SavedStateHandle(mapOf("title" to "Torso", *arguments)),
        location = object : LocationProvider {
            override suspend fun currentFix(): LocationOutcome {
                locating.await()
                fixes++
                return outcome
            }
        },
        compressor = object : PhotoCompressor {
            override suspend fun compress(jpeg: ByteArray, rotationDegrees: Int): ByteArray {
                require(!photoFails) { "not a photo" }
                return jpeg
            }
        },
        startWorkout = StartWorkout(store, store, store, CheckInVerifier(), clock),
        gyms = store,
        clock = clock,
        zone = clock.zone,
    )

    private fun rejectionFor(outcome: LocationOutcome): Rejection {
        this.outcome = outcome
        val viewModel = viewModel()
        viewModel.onPhoto(byteArrayOf(1), 0)
        return (viewModel.state.value as CheckInState.Rejected).reason
    }

    @Test
    fun `nothing is stored until the user starts`() = runTest {
        val viewModel = viewModel()
        viewModel.onPhoto(byteArrayOf(1), 0)

        assertTrue(viewModel.state.value is CheckInState.Verified)
        assertEquals(emptyList<Any>(), store.checkIns.value)
        assertNull(store.activeSession.value)

        viewModel.start(saveAsUsualGym = false)

        assertEquals(CheckInState.Started, viewModel.state.value)
        assertEquals(1, store.checkIns.value.size)
        assertEquals("Torso", store.activeSession.value?.title)
        assertNull(store.usualGym.value)
    }

    @Test
    fun `the camera is needed until the photo arrives and only the last photo counts`() = runTest {
        val viewModel = viewModel()
        viewModel.onCaptureStarted()
        assertEquals(CheckInState.Capturing, viewModel.state.value)
        locating = CompletableDeferred()
        viewModel.onPhoto(byteArrayOf(1), 0)
        assertEquals(CheckInState.Working, viewModel.state.value)

        viewModel.onPhoto(byteArrayOf(2), 0)
        locating.complete(Unit)

        assertEquals(1, fixes)
        assertArrayEquals(byteArrayOf(2), (viewModel.state.value as CheckInState.Verified).photo)
    }

    @Test
    fun `the usual gym is saved only on request`() = runTest {
        val viewModel = viewModel()
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = true)

        assertEquals(GYM, store.usualGym.value)
    }

    @Test
    fun `what was on the screen becomes the session`() = runTest {
        val exercises = listOf(routineExercise("bench_press").copy(weightKg = 82.5), routineExercise("back_squat"))
        val viewModel = viewModel("plan" to PlanCodec.encode(exercises))
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = false)

        assertEquals(exercises, store.activeSession.value?.exercises)
    }

    @Test
    fun `how full the gym was is kept only if the user says it and gets in`() = runTest {
        val viewModel = viewModel()
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = false)
        assertEquals(emptyList<Any>(), store.occupancyReports.value)

        store.discardSession(0)
        viewModel.retry()
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = false, crowd = OccupancyLevel.FULL)

        val report = store.occupancyReports.value.single()
        assertEquals(OccupancyLevel.FULL, report.level)
        assertEquals(store.activeGym.value.id, report.gymId)
        assertEquals(12, report.hour)
    }

    @Test
    fun `every location problem has its own explanation`() = runTest {
        assertEquals(Rejection.NoPermission, rejectionFor(LocationOutcome.PermissionDenied))
        assertEquals(Rejection.LocationDisabled, rejectionFor(LocationOutcome.Disabled))
        assertEquals(Rejection.NoLocation, rejectionFor(LocationOutcome.Unavailable))
        assertEquals(Rejection.MockLocation, rejectionFor(LocationOutcome.Found(FIX.copy(isMock = true))))
        assertEquals(Rejection.LowAccuracy, rejectionFor(LocationOutcome.Found(FIX.copy(accuracyMeters = 5000.0))))
        assertEquals(
            Rejection.StaleLocation,
            rejectionFor(LocationOutcome.Found(FIX.copy(capturedAt = NOW.minusSeconds(86_400)))),
        )
        store.saveUsualGym(GeoPoint(41.0, 2.0))
        assertTrue(rejectionFor(LocationOutcome.Found(FIX)) is Rejection.TooFar)
        assertEquals(emptyList<Any>(), store.checkIns.value)
    }

    @Test
    fun `a photo that cannot be read is rejected and can be retried`() = runTest {
        photoFails = true
        val viewModel = viewModel()
        viewModel.onPhoto(byteArrayOf(1), 0)
        assertEquals(CheckInState.Rejected(Rejection.PhotoFailed), viewModel.state.value)

        photoFails = false
        viewModel.retry()
        assertEquals(CheckInState.Framing, viewModel.state.value)
        viewModel.onPhoto(byteArrayOf(1), 0)
        assertTrue(viewModel.state.value is CheckInState.Verified)
    }
}
