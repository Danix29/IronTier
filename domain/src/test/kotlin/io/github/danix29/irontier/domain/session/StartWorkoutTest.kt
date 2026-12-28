package io.github.danix29.irontier.domain.session

import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.checkin.CheckInResult
import io.github.danix29.irontier.domain.checkin.CheckInVerifier
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StartWorkoutTest {
    private val store = InMemoryStore(profile(), EXERCISES.values)
    private val start = StartWorkout(store, store, store, CheckInVerifier(), Clock.fixed(NOW, ZoneOffset.UTC))
    private val gym = GeoPoint(40.0, -3.0)
    private val fix = LocationFix(gym, 10.0, NOW, isMock = false)
    private val workout = Workout("Torso", listOf(RoutineExercise("bench", 3, SetTarget(6..10, 2), 120)))

    @Test
    fun `an accepted check-in opens the session with its plan`() = runTest {
        val result = start(workout, fix, byteArrayOf(1), saveAsUsualGym = false)

        assertEquals(CheckInResult.Accepted(null), result)
        val session = store.activeSession.value!!
        assertEquals(store.checkIns.value.single().id, session.checkInId)
        assertEquals(workout, Workout(session.title, session.exercises))
        assertNull(store.usualGym.value)
    }

    @Test
    fun `the place can be saved as the usual gym`() = runTest {
        start(workout, fix, byteArrayOf(1), saveAsUsualGym = true)

        assertEquals(gym, store.usualGym.value)
    }

    @Test
    fun `a rejected check-in leaves no trace`() = runTest {
        store.usualGym.value = GeoPoint(41.0, -3.0)
        val rejected = listOf(fix, fix.copy(isMock = true), fix.copy(capturedAt = NOW - Duration.ofMinutes(5)))

        rejected.forEach { start(workout, it, byteArrayOf(1), saveAsUsualGym = true) }

        assertTrue(start.verify(fix) is CheckInResult.TooFar)
        assertNull(store.activeSession.value)
        assertTrue(store.checkIns.value.isEmpty())
        assertEquals(GeoPoint(41.0, -3.0), store.usualGym.value)
    }

    @Test
    fun `an open session is resumed instead of recording a second check-in`() = runTest {
        start(workout, fix, byteArrayOf(1), saveAsUsualGym = false)
        start(Workout("Otra", emptyList()), fix, byteArrayOf(1), saveAsUsualGym = false)

        assertEquals("Torso", store.activeSession.value!!.title)
        assertEquals(1, store.checkIns.value.size)
    }

    @Test
    fun `rest never goes below zero`() {
        val rest = RestPeriod(NOW.plusSeconds(90), Duration.ofSeconds(120))

        assertEquals(Duration.ofSeconds(90), rest.remaining(NOW))
        assertEquals(Duration.ZERO, rest.remaining(NOW.plusSeconds(200)))
        assertTrue(rest.isOver(NOW.plusSeconds(90)))
    }
}
