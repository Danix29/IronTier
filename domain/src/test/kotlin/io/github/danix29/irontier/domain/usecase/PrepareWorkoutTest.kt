package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.coach.CoachSettings
import io.github.danix29.irontier.domain.coach.TodayState
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.TimeVerdict
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PrepareWorkoutTest {
    // Monday 28 December 2026, 19:00 in Madrid.
    private val clock = Clock.fixed(NOW.plusSeconds(6 * 3600), ZoneId.of("Europe/Madrid"))
    private val store = InMemoryStore(profile(), ExerciseCatalog.exercises)

    private fun prepare(store: InMemoryStore = this.store) = PrepareWorkout(
        contexts = LoadCoachContext(store, store, store, store, store, store, store, store, RecoveryCalculator(), clock, clock.zone),
        generatePlan = GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock),
        routines = store,
        settings = store,
    )

    private val benchOnly = Routine(
        name = "Pecho",
        exercises = listOf(RoutineExercise("bench_press", 4, SetTarget(5..5, 2), 180), RoutineExercise("gone", 3, SetTarget(8..12, 2), 90)),
    )

    @Test
    fun `without a profile, a day or a routine there is nothing to prepare`() = runTest {
        assertNull(prepare(InMemoryStore(null, ExerciseCatalog.exercises))(WorkoutSource.PlanDay(0)))
        assertNull(prepare()(WorkoutSource.PlanDay(99)))
        assertNull(prepare()(WorkoutSource.Saved(99)))
    }

    @Test
    fun `a day of the plan is detailed for now and for this gym`() = runTest {
        store.saveMark(BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 1))
        val prepared = prepare()(WorkoutSource.PlanDay(0))!!

        assertTrue(prepared.day.items.isNotEmpty())
        assertTrue(prepared.day.items.all { store.activeGym.value.has(it.traits.station) })
        assertEquals(19, prepared.context.hour)
        assertNotNull(prepared.context.occupancy)
        assertNotNull(prepared.timing.now)
    }

    @Test
    fun `a saved routine keeps what the user wrote and skips deleted exercises`() = runTest {
        val id = store.save(benchOnly)
        val prepared = prepare()(WorkoutSource.Saved(id))!!

        assertEquals("Pecho", prepared.title)
        assertEquals(listOf("bench_press"), prepared.day.items.map { it.exercise.id })
        assertEquals(SetTarget(5..5, 2), prepared.day.items.single().target)
        assertEquals(180, prepared.day.items.single().restSeconds)
    }

    @Test
    fun `rush hour mode changes the busy station of a saved routine`() = runTest {
        val id = store.save(benchOnly)
        val prepared = prepare()(WorkoutSource.Saved(id), TodayState(isPeakMode = true))!!

        assertEquals("bench_press", prepared.day.items.single().replaces?.id)
    }

    @Test
    fun `what the user saw changes the verdict`() = runTest {
        val id = store.save(benchOnly)
        assertEquals(TimeVerdict.SATURATED, prepare()(WorkoutSource.Saved(id))!!.timing.now!!.verdict)

        repeat(12) { store.addReport(OccupancyReport(store.activeGym.value.id, java.time.DayOfWeek.MONDAY, 19, OccupancyLevel.EMPTY, NOW)) }
        assertEquals(TimeVerdict.OPTIMAL, prepare()(WorkoutSource.Saved(id))!!.timing.now!!.verdict)
    }

    @Test
    fun `swapping an exercise keeps its place and updates the time`() = runTest {
        val id = store.save(benchOnly.copy(exercises = listOf(benchOnly.exercises.first(), RoutineExercise("plank", 3, SetTarget(30..60, 2), 60))))
        val prepared = prepare()(WorkoutSource.Saved(id))!!
        val other = prepared.substitutes(0).first()
        val swapped = prepared.swap(0, other)

        assertEquals(listOf(other.exercise.id, "plank"), swapped.day.items.map { it.exercise.id })
        assertEquals("bench_press", swapped.day.items.first().replaces?.id)
        assertTrue(swapped.day.time.totalSeconds != prepared.day.time.totalSeconds)
        assertEquals(other.exercise.id, swapped.day.toRoutineExercises().first().exerciseId)
    }

    @Test
    fun `the time available shortens the session`() = runTest {
        val long = prepare()(WorkoutSource.PlanDay(0))!!.day.time.totalMinutes
        store.save(CoachSettings(sessionMinutes = 30))
        val short = prepare()(WorkoutSource.PlanDay(0))!!.day.time.totalMinutes

        assertTrue(short <= 30 && short < long, "$short / $long")
    }
}
