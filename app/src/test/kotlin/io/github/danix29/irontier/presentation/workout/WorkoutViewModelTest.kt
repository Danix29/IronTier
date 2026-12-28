package io.github.danix29.irontier.presentation.workout

import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.coach.Readiness
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.LoadCoachContext
import io.github.danix29.irontier.domain.usecase.PrepareWorkout
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import io.github.danix29.irontier.presentation.MainDispatcher
import java.time.Clock
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcher::class)
class WorkoutViewModelTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)
    private val viewModel = WorkoutViewModel(
        PrepareWorkout(
            LoadCoachContext(store, store, store, store, store, store, store, store, RecoveryCalculator(), clock, clock.zone),
            GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock),
            store,
            store,
        ),
        store, store, store, store, store, store, store,
    )

    private fun waitFor(condition: (WorkoutState) -> Boolean): WorkoutState =
        runBlocking { withTimeout(5_000) { viewModel.state.first { it != null && condition(it) }!! } }

    private val WorkoutState.ids get() = prepared.day.items.map { it.exercise.id }

    private fun openBench(): WorkoutState {
        val id = runBlocking { store.save(Routine("Pecho", listOf(RoutineExercise("bench_press", 4, SetTarget(6..8, 2), 180)))) }
        viewModel.open(WorkoutSource.Saved(id))
        return waitFor { it.source == WorkoutSource.Saved(id) }
    }

    @Test
    fun `a busy station is swapped, swapped again and restored`() {
        val before = openBench()
        val first = before.prepared.substitutes(0).first()

        viewModel.swap(before.prepared.day.items[0], first)
        val once = waitFor { it.ids == listOf(first.exercise.id) }
        assertEquals(setOf(first.exercise.id), once.swapped)

        val second = once.prepared.substitutes(0).first()
        viewModel.swap(once.prepared.day.items[0], second)
        val twice = waitFor { it.ids == listOf(second.exercise.id) }

        viewModel.restore(twice.prepared.day.items[0])
        assertTrue(waitFor { it.ids == listOf("bench_press") }.swapped.isEmpty())
    }

    @Test
    fun `how the user feels changes the work of the day and keeps the swaps`() {
        val before = openBench()
        val other = before.prepared.substitutes(0).first()
        viewModel.swap(before.prepared.day.items[0], other)

        viewModel.setReadiness(Readiness.LOW)

        assertEquals(listOf(other.exercise.id), waitFor { it.today.readiness == Readiness.LOW }.ids)
    }

    @Test
    fun `another day starts without the swaps of the previous one`() {
        val before = openBench()
        viewModel.swap(before.prepared.day.items[0], before.prepared.substitutes(0).first())
        viewModel.open(WorkoutSource.PlanDay(0))
        assertTrue(waitFor { it.source == WorkoutSource.PlanDay(0) }.swapped.isEmpty())
    }

    @Test
    fun `changing the gym prepares the workout again`() {
        openBench()
        val gym = store.activeGym.value
        val small = gym.copy(loads = gym.loads.copy(barKg = 10.0))
        runBlocking { store.saveGym(small) }
        val after = waitFor { it.prepared.context.gym == small }
        assertNotEquals(gym, after.prepared.context.gym)
    }

    @Test
    fun `the short session is only for today and leaves the settings alone`() {
        viewModel.open(WorkoutSource.PlanDay(0))
        val usual = waitFor { it.source == WorkoutSource.PlanDay(0) }
        viewModel.setShort(true)
        val short = waitFor { it.today.isShort }
        assertTrue(short.prepared.day.time.totalMinutes <= 25 && usual.ids.size > short.ids.size)
        assertEquals(null, store.coachSettings.value.sessionMinutes)
    }
}
