package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.model.FinishedSession
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.WorkoutSession
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SharedSessionTest {
    private val start = Instant.parse("2026-12-28T10:00:00Z")
    private val gym = GeoPoint(40.0, -3.0)
    private val catalog = ExerciseCatalog.exercises.associateBy { it.id }
    private val checkIn = CheckIn(gym, 10.0, start, "checkin_1.webp", id = 4)

    private fun set(exercise: String, weight: Double, reps: Int, minute: Long, session: Long = 9) = PerformedSet(
        sessionId = session,
        exerciseId = exercise,
        completedAt = start.plusSeconds(minute * 60),
        bodyWeightKg = 80.0,
        rir = 1,
        weightKg = weight,
        reps = reps,
    )

    private fun share(
        sets: List<PerformedSet>,
        history: List<PerformedSet> = emptyList(),
        checkIn: CheckIn? = this.checkIn,
        hideLocation: Boolean = true,
    ) = SharedSession.of(
        FinishedSession(WorkoutSession(9, start, start.plusSeconds(3_600), checkIn?.id, "Torso"), sets, checkIn),
        history,
        catalog,
        hideLocation,
    )

    @Test
    fun `it is identified by its start, which survives reinstalling`() {
        val shared = share(listOf(set("bench_press", 80.0, 8, 5)))!!

        assertEquals(start.toEpochMilli(), shared.id)
        assertEquals("Torso", shared.workout.title)
        assertEquals(start.plusSeconds(3_600), shared.workout.completedAt)
        assertEquals(3_600, shared.durationSeconds)
    }

    @Test
    fun `volume adds only external load, so body weight cannot be worked out`() {
        val shared = share(listOf(set("bench_press", 80.0, 8, 5), set("pull_up", 0.0, 10, 10), set("pull_up", 10.0, 5, 15)))!!

        assertEquals(3, shared.sets)
        assertEquals(690.0, shared.volumeKg)
    }

    @Test
    fun `records are counted against what came before each set`() {
        val history = listOf(set("bench_press", 80.0, 5, -9_000, session = 1))
        val shared = share(
            listOf(
                set("bench_press", 85.0, 5, 5),
                set("bench_press", 85.0, 5, 10),
                set("bench_press", 90.0, 5, 15),
                set("back_squat", 100.0, 5, 20),
            ),
            history,
        )!!

        assertEquals(2, shared.records)
    }

    @Test
    fun `coordinates leave only when allowed, but the check-in always counts`() {
        val sets = listOf(set("bench_press", 80.0, 8, 5))

        assertNull(share(sets)!!.location)
        assertTrue(share(sets)!!.isGymVerified)
        assertEquals(gym, share(sets, hideLocation = false)!!.location)
        assertFalse(share(sets, checkIn = null)!!.isGymVerified)
    }

    @Test
    fun `without known exercises there is nothing to share`() {
        assertNull(share(emptyList()))
        assertNull(share(listOf(set("deleted", 80.0, 8, 5))))
    }

    @Test
    fun `sets of deleted exercises are left out of every total`() {
        val shared = share(listOf(set("deleted", 80.0, 8, 5), set("bench_press", 50.0, 10, 6)))!!

        assertEquals(1, shared.sets)
        assertEquals(500.0, shared.volumeKg)
    }
}
