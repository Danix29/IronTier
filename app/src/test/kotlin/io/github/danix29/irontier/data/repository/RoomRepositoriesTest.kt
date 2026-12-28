package io.github.danix29.irontier.data.repository

import io.github.danix29.irontier.data.CHECK_IN
import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.inMemoryDatabase
import io.github.danix29.irontier.data.local.CatalogSeeder
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.routine.Routine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomRepositoriesTest {
    private val database = inMemoryDatabase()
    private val exercises = RoomExerciseRepository(database.exercises())
    private val mobility = RoomMobilityRepository(database.mobility())
    private val routines = RoomRoutineRepository(database.routines())
    private val workouts = RoomWorkoutRepository(database.workouts())
    private val checkIns = RoomCheckInRepository(database.checkIns())

    @After
    fun close() = database.close()

    @Test
    fun `a new database contains the whole catalog unchanged`() = runTest {
        assertEquals(ExerciseCatalog.exercises.toSet(), exercises.exercises.first().toSet())
        assertEquals(ExerciseCatalog.exercises.size, exercises.exercises.first().size)
        assertEquals(MobilityCatalog.drills.toSet(), mobility.drills.first().toSet())
    }

    @Test
    fun `seeding again repairs the catalog without touching user data`() = runTest {
        exercises.save(CUSTOM_EXERCISE)
        routines.save(Routine("Torso", listOf(routineExercise("bench_press"))))
        val db = database.openHelper.writableDatabase
        db.execSQL("UPDATE exercises SET name = 'viejo' WHERE id = 'bench_press'")

        CatalogSeeder.seed(db)

        assertEquals((ExerciseCatalog.exercises + CUSTOM_EXERCISE).toSet(), exercises.exercises.first().toSet())
        assertEquals(1, routines.routines.first().single().exercises.size)
    }

    @Test
    fun `custom exercises can be created, edited and deleted`() = runTest {
        exercises.save(CUSTOM_EXERCISE)
        exercises.save(CUSTOM_EXERCISE.copy(name = "Renombrado"))
        assertEquals("Renombrado", exercises.exercises.first().single { it.isCustom }.name)

        exercises.delete(CUSTOM_EXERCISE.id)
        assertTrue(exercises.exercises.first().none { it.isCustom })
    }

    @Test
    fun `built-in exercises are read-only`() = runTest {
        val builtIn = ExerciseCatalog.exercises.first()

        assertTrue(runCatching { exercises.save(builtIn.copy(name = "x")) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(
            runCatching { exercises.save(CUSTOM_EXERCISE.copy(id = builtIn.id)) }.exceptionOrNull() is IllegalArgumentException,
        )
        exercises.delete(builtIn.id)

        assertEquals(ExerciseCatalog.exercises.toSet(), exercises.exercises.first().toSet())
    }

    @Test
    fun `deleting a custom exercise cleans routines but keeps history`() = runTest {
        exercises.save(CUSTOM_EXERCISE)
        routines.save(Routine("Brazo", listOf(routineExercise(CUSTOM_EXERCISE.id), routineExercise("barbell_curl"))))
        val set = performedSet(workouts.startSession(NOW, null), CUSTOM_EXERCISE.id)
        workouts.add(listOf(set))

        exercises.delete(CUSTOM_EXERCISE.id)

        assertEquals(listOf("barbell_curl"), routines.routines.first().single().exercises.map { it.exerciseId })
        assertEquals(listOf(set), workouts.setsSince(NOW).first())
    }

    @Test
    fun `routines keep their exercise order, even with repeats`() = runTest {
        val order = listOf("plank", "bench_press", "back_squat", "bench_press")
        val id = routines.save(Routine("Mixta", order.map(::routineExercise)))

        assertEquals(Routine("Mixta", order.map(::routineExercise), id), routines.routines.first().single())
    }

    @Test
    fun `editing a routine replaces its exercises`() = runTest {
        val id = routines.save(Routine("A", listOf(routineExercise("plank"), routineExercise("bench_press"))))
        val edited = Routine("B", listOf(routineExercise("back_squat")), id)

        assertEquals(id, routines.save(edited))
        assertEquals(listOf(edited), routines.routines.first())
    }

    @Test
    fun `a duplicated routine is independent`() = runTest {
        val id = routines.save(Routine("A", listOf(routineExercise("plank"))))
        routines.save(routines.routines.first().single().duplicate("A (copia)"))

        routines.delete(id)

        assertEquals(listOf("A (copia)"), routines.routines.first().map { it.name })
        assertEquals(1, routines.routines.first().single().exercises.size)
    }

    @Test
    fun `saving a routine with an unknown exercise or id changes nothing`() = runTest {
        val id = routines.save(Routine("A", listOf(routineExercise("plank"))))

        assertTrue(runCatching { routines.save(Routine("X", listOf(routineExercise("nope")), id)) }.isFailure)
        assertTrue(runCatching { routines.save(Routine("X", emptyList(), id = 99)) }.isFailure)

        assertEquals(listOf(Routine("A", listOf(routineExercise("plank")), id)), routines.routines.first())
    }

    @Test
    fun `sets are read from the requested instant on, in order`() = runTest {
        val session = workouts.startSession(NOW.minusSeconds(100), null)
        val before = performedSet(session, at = NOW.minusMillis(1))
        val atLimit = performedSet(session, at = NOW)
        val after = performedSet(session, "back_squat", at = NOW.plusSeconds(60))
        workouts.add(listOf(after, before, atLimit))

        assertEquals(listOf(atLimit, after), workouts.setsSince(NOW).first())
    }

    @Test
    fun `a set needs an existing session`() = runTest {
        assertTrue(runCatching { workouts.add(listOf(performedSet(session = 42))) }.isFailure)
    }

    @Test
    fun `only one session can be in progress`() = runTest {
        assertNull(workouts.activeSession.first())
        val checkIn = checkIns.add(CHECK_IN)
        val id = workouts.startSession(NOW, checkIn)

        assertEquals(id, workouts.startSession(NOW.plusSeconds(1), null))
        assertEquals(WorkoutSession(id, NOW, checkInId = checkIn), workouts.activeSession.first())

        workouts.finishSession(id, NOW.plusSeconds(3600))
        assertNull(workouts.activeSession.first())
        assertTrue(workouts.startSession(NOW.plusSeconds(7200), null) != id)
    }

    @Test
    fun `a clock moving backwards cannot corrupt a session`() = runTest {
        val id = workouts.startSession(NOW, null)

        workouts.finishSession(id, NOW.minusSeconds(3600))

        assertEquals(NOW, database.workouts().getSessions().single().endedAt)
    }

    @Test
    fun `check-ins are listed newest first`() = runTest {
        val old = CHECK_IN.copy(capturedAt = NOW.minusSeconds(86_400), photoFileName = "old.webp")
        val oldId = checkIns.add(old)
        val newId = checkIns.add(CHECK_IN)

        assertEquals(listOf(CHECK_IN.copy(id = newId), old.copy(id = oldId)), checkIns.checkIns.first())
    }
}
