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
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.session.StartWorkout
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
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

    @Before
    fun setMain() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun resetMain() = Dispatchers.resetMain()

    private fun viewModel(vararg arguments: Pair<String, Any?>) = CheckInViewModel(
        savedState = SavedStateHandle(mapOf("title" to "Torso", *arguments)),
        location = object : LocationProvider {
            override suspend fun currentFix() = outcome
        },
        compressor = object : PhotoCompressor {
            override suspend fun compress(jpeg: ByteArray, rotationDegrees: Int): ByteArray {
                require(!photoFails) { "not a photo" }
                return jpeg
            }
        },
        startWorkout = StartWorkout(store, store, store, CheckInVerifier(), clock),
        generatePlan = GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock),
        routines = store,
        settings = store,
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
    fun `the usual gym is saved only on request`() = runTest {
        val viewModel = viewModel()
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = true)

        assertEquals(GYM, store.usualGym.value)
    }

    @Test
    fun `the day of the plan becomes the session`() = runTest {
        val viewModel = viewModel("planDay" to 0)
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = false)

        assertTrue(store.activeSession.value!!.exercises.isNotEmpty())
    }

    @Test
    fun `a saved routine becomes the session`() = runTest {
        val exercises = listOf(routineExercise("bench_press"))
        val id = store.save(Routine("Mía", exercises))
        val viewModel = viewModel("routineId" to id)
        viewModel.onPhoto(byteArrayOf(1), 0)
        viewModel.start(saveAsUsualGym = false)

        assertEquals(exercises, store.activeSession.value?.exercises)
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
