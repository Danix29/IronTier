package io.github.danix29.irontier.presentation.session

import androidx.lifecycle.viewModelScope
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.FakeRestTimer
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.session.ObserveActiveWorkout
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.social.GhostDelta
import io.github.danix29.irontier.domain.social.GhostExercise
import io.github.danix29.irontier.domain.social.GhostLead
import io.github.danix29.irontier.domain.social.GhostRival
import io.github.danix29.irontier.domain.social.GhostSet
import io.github.danix29.irontier.domain.social.GhostWorkout
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.usecase.FindSubstitutes
import io.github.danix29.irontier.domain.usecase.LoadCoachContext
import io.github.danix29.irontier.presentation.MainDispatcher
import io.github.danix29.irontier.presentation.social.FakeSocial
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcher::class)
class SessionViewModelTest {
    private val clock = Clock.fixed(NOW, ZoneOffset.UTC)
    private val store = InMemoryStore(PROFILE, ExerciseCatalog.exercises)
    private val timer = FakeRestTimer(clock)
    private val social = FakeSocial()

    private suspend fun TestScope.open(workout: Workout = WORKOUT): SessionViewModel {
        store.startSession(NOW, 1, workout)
        val observe = ObserveActiveWorkout(store, store, store, store, ProgressionEngine(), clock, Dispatchers.Unconfined)
        val viewModel = SessionViewModel(
            observe, store, store, timer, social, social, social, clock,
            FindSubstitutes(LoadCoachContext(store, store, store, store, store, store, store, store, RecoveryCalculator(), clock, clock.zone)),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val SessionViewModel.active get() = state.value as SessionState.Active

    @Test
    fun `logging stores the edited set and starts the rest`() = runTest {
        val viewModel = open()
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 62.5, amount = 7, rir = 1))

        viewModel.logSet()

        val set = store.sets.value.single()
        assertEquals("bench_press", set.exerciseId)
        assertEquals(62.5, set.weightKg)
        assertEquals(7, set.reps)
        assertEquals(1, set.rir)
        assertEquals(PROFILE.weightKg, set.bodyWeightKg)
        assertEquals(Duration.ofSeconds(120), timer.rest.value?.total)
        assertEquals(62.5, viewModel.active.draft?.weightKg)
    }

    @Test
    fun `a busy station is replaced for the sets that are left`() = runTest {
        val viewModel = open()
        viewModel.logSet()

        viewModel.findSubstitutes(viewModel.active.current!!)
        val options = viewModel.substitutes.first { it != null }!!
        assertTrue(options.none { it.exercise.id == "bench_press" || it.exercise.id == "back_squat" })

        viewModel.substitute(options.first())

        assertEquals(options.first().exercise.id, viewModel.active.current?.exercise?.id)
        val plan = store.activeSession.value!!.exercises
        assertEquals(listOf("bench_press", options.first().exercise.id, "back_squat"), plan.map { it.exerciseId })
        assertEquals(listOf(1, 2), plan.take(2).map { it.sets })
        assertEquals(1, viewModel.active.totalSets)
    }

    @Test
    fun `a collapse in repetitions earns a longer rest`() = runTest {
        val viewModel = open()
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 60.0, amount = 10))
        viewModel.logSet()
        assertEquals(Duration.ofSeconds(120), timer.rest.value!!.total)
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 60.0, amount = 5))

        viewModel.logSet()

        assertTrue(timer.rest.value!!.total > Duration.ofSeconds(120))
    }

    @Test
    fun `timed exercises store seconds instead of reps`() = runTest {
        val viewModel = open(Workout("Core", listOf(routineExercise("plank"))))
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 0.0, amount = 45))

        viewModel.logSet()

        assertEquals(45, store.sets.value.single().durationSeconds)
        assertEquals(0, store.sets.value.single().reps)
    }

    @Test
    fun `a finished exercise gives way to the next one`() = runTest {
        val viewModel = open()
        viewModel.choose(0)

        repeat(3) { viewModel.logSet() }

        assertEquals("back_squat", viewModel.active.current?.exercise?.id)
        assertEquals(3, viewModel.active.totalSets)
    }

    @Test
    fun `there is no rest after the last set of the session`() = runTest {
        val viewModel = open()
        repeat(5) { viewModel.logSet() }
        assertTrue(timer.rest.value != null)
        timer.stop()

        viewModel.logSet()

        assertTrue(viewModel.active.isComplete)
        assertNull(timer.rest.value)
    }

    @Test
    fun `undo removes only the last set of the exercise and its rest`() = runTest {
        val viewModel = open()
        repeat(2) { viewModel.logSet() }

        viewModel.undo()

        assertEquals(1, store.sets.value.size)
        assertEquals("bench_press", viewModel.active.current?.exercise?.id)
        assertNull(timer.rest.value)
    }

    @Test
    fun `undoing the last set of a finished exercise reopens it`() = runTest {
        val viewModel = open()
        repeat(3) { viewModel.logSet() }
        viewModel.choose(0)

        viewModel.undo()

        assertEquals("bench_press", viewModel.active.current?.exercise?.id)
        assertEquals(2, viewModel.active.current?.done?.size)
    }

    @Test
    fun `a free session grows with the exercises added`() = runTest {
        val viewModel = open(Workout("Libre", emptyList()))
        assertNull(viewModel.active.current)

        viewModel.addExercise(ExerciseCatalog.exercises.first { it.id == "back_squat" })

        assertEquals("back_squat", viewModel.active.current?.exercise?.id)
        assertTrue(viewModel.active.draft != null)
    }

    @Test
    fun `exercises with sets cannot be removed`() = runTest {
        val viewModel = open()
        viewModel.logSet()
        val (bench, squat) = viewModel.active.workout.exercises

        viewModel.removeExercise(bench)
        assertEquals(2, viewModel.active.workout.exercises.size)

        viewModel.removeExercise(squat)
        assertEquals(listOf("bench_press"), viewModel.active.workout.exercises.map { it.exercise.id })
    }

    @Test
    fun `the number of sets stays within its limits`() = runTest {
        val viewModel = open()
        viewModel.changeSets(viewModel.active.workout.exercises[1], 5)
        assertEquals(5, viewModel.active.workout.exercises[1].plan.sets)

        viewModel.changeSets(viewModel.active.workout.exercises[1], 0)
        assertEquals(5, viewModel.active.workout.exercises[1].plan.sets)
    }

    @Test
    fun `finishing stops the rest and ends the session`() = runTest {
        val viewModel = open()
        viewModel.logSet()

        viewModel.finish()

        assertEquals(SessionState.Ended, viewModel.state.value)
        assertNull(timer.rest.value)
        assertEquals(1, store.sets.value.size)
    }

    @Test
    fun `discarding also deletes the sets`() = runTest {
        val viewModel = open()
        viewModel.logSet()

        viewModel.discard()

        assertEquals(SessionState.Ended, viewModel.state.value)
        assertEquals(emptyList<Any>(), store.sets.value)
    }

    private val ghost = GhostRival(
        "Ana",
        GhostWorkout(
            "Torso",
            NOW,
            listOf(GhostExercise("bench_press", "Press banca", listOf(GhostSet(60.0, 8, 0, 2, 80.0), GhostSet(65.0, 6, 0, 1, 80.0)))),
        ),
    )

    @Test
    fun `without a ghost there is no race`() = runTest {
        assertNull(open().active.race)
    }

    @Test
    fun `the race follows the ghost set by set and what is being written`() = runTest {
        social.rival.value = ghost
        val viewModel = open()
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 62.5, amount = 9, rir = 1))

        val before = viewModel.active.race!!
        assertEquals(60.0, before.reference?.weightKg)
        assertEquals(GhostDelta(2.5, 1, 0, GhostLead.AHEAD), before.next)
        assertEquals(emptyList<Any>(), before.done)

        viewModel.logSet()
        viewModel.logSet()

        val after = viewModel.active.race!!
        assertEquals(listOf(GhostLead.AHEAD), after.done.take(1).map { it?.lead })
        assertEquals(2, after.done.size)
        assertNull(after.reference, "the ghost only did two sets")
        assertNull(after.next)
    }

    @Test
    fun `outside a room nothing is announced`() = runTest {
        val viewModel = open()
        viewModel.logSet()
        assertEquals(emptyList<Any>(), social.announced)
        assertEquals(emptyList<Any>(), social.rests)
    }

    @Test
    fun `in a room the set, its record and the rest are announced`() = runTest {
        store.sets.value = listOf(performedSet(99, at = NOW.minusSeconds(90_000)))
        social.open()
        val viewModel = open()
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 200.0, amount = 5, rir = 0))

        viewModel.logSet()
        viewModel.edit(viewModel.active.draft!!.copy(weightKg = 100.0, amount = 5, rir = 0))
        viewModel.logSet()

        assertEquals(LiveSet("bench_press", 200.0, 5, 0, isRecord = true), social.announced.first())
        assertEquals(listOf(true, false), social.announced.map { it.isRecord })
        assertEquals(listOf(120, 120), social.rests)
    }

    @Test
    fun `a set logged while looking for a substitute is not lost`() = runTest {
        val viewModel = open()

        viewModel.findSubstitutes(viewModel.active.current!!)
        viewModel.logSet()

        assertEquals(1, store.sets.value.size)
        viewModel.substitutes.first { it != null } // Nothing may be left running after the test.
    }

    @Test
    fun `a record is announced once, and the first time an exercise is done is not one`() = runTest {
        val viewModel = open()
        val records = mutableListOf<Double>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.records.collect { records += it.weightKg } }

        listOf(80.0, 90.0, 85.0).forEach {
            viewModel.edit(viewModel.active.draft!!.copy(weightKg = it, amount = 5, rir = 0))
            viewModel.logSet()
        }

        assertEquals(listOf(90.0), records)
        assertEquals(emptyList<Any>(), social.announced)
    }

    @Test
    fun `finishing shares the session, leaves the room and lets the ghost go`() = runTest {
        social.rival.value = ghost
        social.open()
        val viewModel = open()
        viewModel.logSet()
        val id = viewModel.active.workout.session.id

        viewModel.finish()

        assertEquals(listOf(id), social.shared)
        assertEquals(RoomState.Closed(), social.state.value)
        assertNull(social.rival.value)
    }

    /** What navigation does: the screen goes away with its scope as soon as the session ends. */
    private fun TestScope.closeWhenEnded(viewModel: SessionViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.first { it == SessionState.Ended }
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `finishing is completed although the screen closes halfway`() = runTest {
        social.rival.value = ghost
        social.open()
        val viewModel = open()
        viewModel.logSet()
        closeWhenEnded(viewModel)

        viewModel.finish()

        assertFalse(viewModel.viewModelScope.isActive)
        assertEquals(1, social.shared.size)
        assertEquals(RoomState.Closed(), social.state.value)
        assertNull(social.rival.value)
    }

    @Test
    fun `discarding also leaves the room and the ghost although the screen closes halfway`() = runTest {
        social.rival.value = ghost
        social.open()
        val viewModel = open()
        closeWhenEnded(viewModel)

        viewModel.discard()

        assertEquals(RoomState.Closed(), social.state.value)
        assertNull(social.rival.value)
    }

    @Test
    fun `a session without sets or discarded is not shared`() = runTest {
        open().finish()
        val second = open()
        second.logSet()
        second.discard()

        assertEquals(emptyList<Any>(), social.shared)
    }
}
