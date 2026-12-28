package io.github.danix29.irontier.domain.session

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.PLANK
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.coach.Breathing
import io.github.danix29.irontier.domain.coach.CATALOG
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.routine.ProgressionDecision
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.set
import java.time.Clock
import java.time.ZoneOffset
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private const val SESSION = 7L

class ActiveWorkoutTest {
    private val store = InMemoryStore(profile(weightKg = 80.0), EXERCISES.values)
    private val observe = ObserveActiveWorkout(
        store, store, store, store, ProgressionEngine(), Clock.fixed(NOW, ZoneOffset.UTC),
    )

    private fun planned(id: String, sets: Int = 3) = RoutineExercise(id, sets, SetTarget(6..10, 2), 120)

    private fun open(vararg exercises: RoutineExercise) {
        store.activeSession.value = WorkoutSession(SESSION, NOW, title = "Torso", exercises = exercises.toList())
    }

    private fun done(weight: Double, reps: Int) = set(BENCH, weight, reps, rir = 2, sessionId = SESSION)

    private suspend fun workout() = checkNotNull(observe().first())

    private suspend fun record(vararg sets: PerformedSet) = store.add(sets.toList())

    @Test
    fun `there is nothing to show without a session`() = runTest {
        assertNull(observe().first())
    }

    @Test
    fun `the plan is calculated away from the thread of the screen`() = runTest {
        open(planned("bench"))
        val threads = mutableSetOf<String>()
        val catalog = object : ExerciseRepository by store {
            override val exercises = store.exercises.onEach { threads += Thread.currentThread().name }
        }
        Executors.newSingleThreadExecutor { Thread(it, "coach") }.asCoroutineDispatcher().use { coach ->
            ObserveActiveWorkout(store, catalog, store, store, ProgressionEngine(), Clock.fixed(NOW, ZoneOffset.UTC), coach)().first()
        }

        assertTrue(threads.isNotEmpty() && threads.all { it.startsWith("coach") }, "$threads")
    }

    @Test
    fun `the suggestion ignores what was done today`() = runTest {
        open(planned("bench"))
        record(set(BENCH, 80.0, 10, rir = 2, at = daysAgo(3)))
        assertEquals(82.5, workout().exercises.single().suggestion.weightKg)

        record(done(82.5, 6))

        val exercise = workout().exercises.single()
        assertEquals(82.5, exercise.suggestion.weightKg)
        assertEquals(ProgressionDecision.INCREASE_LOAD, exercise.suggestion.decision)
        assertEquals(1, exercise.done.size)
    }

    @Test
    fun `previous shows only the last session`() = runTest {
        open(planned("bench"))
        record(set(BENCH, 70.0, 8, at = daysAgo(10)), set(BENCH, 80.0, 8, at = daysAgo(3)))

        assertEquals(listOf(80.0), workout().exercises.single().previous.map { it.weightKg })
    }

    @Test
    fun `a repeated exercise fills its first block before the second`() = runTest {
        open(planned("bench", sets = 2), planned("plank"), planned("bench", sets = 1))
        repeat(4) { record(done(80.0, 8)) }

        assertEquals(listOf(2, 0, 2), workout().exercises.map { it.done.size })
        assertTrue(workout().exercises.last().isComplete)
    }

    @Test
    fun `a deleted exercise disappears without moving the others`() = runTest {
        open(planned("deleted"), planned("bench"))

        assertEquals(listOf(1), workout().exercises.map { it.position })
    }

    @Test
    fun `the planned weight wins over the progression`() = runTest {
        open(planned("bench").copy(weightKg = 72.5))
        record(set(BENCH, 100.0, 8, rir = 2, at = daysAgo(3)))

        assertEquals(72.5, workout().exercises.single().nextSet().weightKg)
    }

    @Test
    fun `a set harder than planned lowers the next one and a drop in repetitions lengthens the rest`() = runTest {
        open(planned("bench").copy(weightKg = 80.0))
        assertEquals(120, workout().exercises.single().restSeconds)

        record(set(BENCH, 80.0, 10, rir = 2, at = NOW, sessionId = store.activeSession.value!!.id))
        record(set(BENCH, 80.0, 6, rir = 0, at = NOW, sessionId = store.activeSession.value!!.id))

        val bench = workout().exercises.single()
        assertEquals(75.0, bench.nextSet().weightKg)
        assertEquals(150, bench.restSeconds)
    }

    @Test
    fun `with a strength goal the sets after the first one are lighter`() = runTest {
        store.save(profile(weightKg = 80.0).copy(goal = TrainingGoal.STRENGTH))
        open(planned("bench").copy(weightKg = 100.0))
        assertEquals(100.0, workout().exercises.single().nextSet().weightKg)

        record(set(BENCH, 100.0, 6, rir = 2, at = NOW, sessionId = store.activeSession.value!!.id))
        assertEquals(90.0, workout().exercises.single().nextSet().weightKg)
    }

    @Test
    fun `the first compound gets approach sets`() = runTest {
        open(planned("bench"), planned("custom_curl"))
        record(set(BENCH, 100.0, 8, rir = 2, at = daysAgo(3)))

        val (bench, curl) = workout().exercises
        assertEquals(listOf(40.0, 60.0, 75.0, 85.0), bench.rampSets.map { it.weightKg })
        assertTrue(curl.rampSets.isEmpty())
    }

    @Test
    fun `the next set starts from the suggestion, then from the last set`() = runTest {
        open(planned("bench"))
        record(set(BENCH, 80.0, 7, rir = 2, at = daysAgo(3)))
        assertEquals(SetDraft(80.0, 8, 2), workout().exercises.single().nextSet())

        record(done(77.5, 6))
        assertEquals(SetDraft(77.5, 8, 2), workout().exercises.single().nextSet())
    }

    @Test
    fun `an unknown load starts from the lightest one`() = runTest {
        open(planned("bench"), planned("custom_curl"), planned("pull_up"))

        assertEquals(listOf(20.0, 4.0, 0.0), workout().exercises.map { it.nextSet().weightKg })
    }

    @Test
    fun `exercises added by hand get sensible targets`() {
        val user = profile()

        assertEquals(RoutineExercise("bench", 3, SetTarget(6..10, 2), 120), SetPrescription.defaultFor(BENCH, user))
        assertEquals(75, SetPrescription.defaultFor(CUSTOM_CURL, user).restSeconds)
        assertEquals(30..60, SetPrescription.defaultFor(PLANK, user).target.range)
        assertEquals(120, SetPrescription.defaultFor(PULL_UP, user).restSeconds)
    }

    @Test
    fun `R043 the two exercises of a superset take turns`() = runTest {
        val pair = listOf(planned("bench", sets = 2), planned("pull_up", sets = 2)).map { it.copy(superset = 1) }
        open(*pair.toTypedArray(), planned("bench", sets = 1))
        val order = mutableListOf<Int>()
        var position: Int? = 0
        while (position != null) {
            order += position
            val workout = observe().first()!!
            val current = workout.exercises[position]
            position = workout.afterSetOf(current)
            store.add(listOf(set(current.exercise, 60.0, 8, rir = 2, sessionId = SESSION)))
        }
        assertEquals(listOf(0, 1, 0, 1), order)
    }

    @Test
    fun `R051 the buttons go through the weights of the gym`() = runTest {
        open(planned("bench"))
        store.saveGym(GymProfile.complete("home", "Casa").copy(loads = GymLoads(barKg = 15.0, platesKg = listOf(20.0, 10.0))))
        store.selectGym("home")
        val bench = observe().first()!!.exercises.single()
        assertEquals(listOf(75.0, 55.0, 15.0), listOf(bench.heavierThan(55.0), bench.lighterThan(75.0), bench.lighterThan(15.0)))
    }

    @Test
    fun `R099 the session says how to breathe with this load`() = runTest {
        val heavy = planned("back_squat").copy(target = SetTarget(3..5, 2))
        store.exercises.value = CATALOG.values.toList()
        open(heavy, planned("back_squat"), planned("plank"))
        assertEquals(listOf(Breathing.VALSALVA, Breathing.EXHALE_ON_EFFORT, Breathing.STEADY), observe().first()!!.exercises.map { it.breathing })
    }

    @Test
    fun `R070 the stretches are for what was really trained`() = runTest {
        open(planned("bench"), planned("pull_up"))
        store.add(listOf(done(60.0, 8)))
        assertTrue(observe().first()!!.coolDown.single().startsWith("Pectoral"))
    }
}
