package io.github.danix29.irontier.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.DETAILED_EXERCISE
import io.github.danix29.irontier.data.FIX
import io.github.danix29.irontier.data.GYM
import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.PHOTO
import io.github.danix29.irontier.data.WORKOUT
import io.github.danix29.irontier.data.inMemoryDatabase
import io.github.danix29.irontier.data.local.CatalogSeeder
import io.github.danix29.irontier.data.local.PhotoStore
import io.github.danix29.irontier.data.performedSet
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.model.WorkoutSession
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.session.Workout
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    private val folder = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "photos")
    private val checkIns = RoomCheckInRepository(database.checkIns(), PhotoStore(folder))

    @After
    fun close() = database.close()

    @Test
    fun `a new database contains the whole catalog unchanged`() = runTest {
        assertEquals(ExerciseCatalog.exercises.toSet(), exercises.exercises.first().toSet())
        assertEquals(ExerciseCatalog.exercises.size, exercises.exercises.first().size)
        assertEquals(MobilityCatalog.drills.toSet(), mobility.drills.first().toSet())
    }

    @Test
    fun `loads, tempo and supersets are saved with the plan`() = runTest {
        val plan = listOf(DETAILED_EXERCISE, routineExercise("back_squat"))

        val id = routines.save(Routine("Detallada", plan))
        workouts.startSession(NOW, null, Workout("Hoy", plan))

        assertEquals(plan, routines.routines.first().single { it.id == id }.exercises)
        assertEquals(plan, workouts.activeSession.first()!!.exercises)
    }

    @Test
    fun `finished sessions count with or without check-in`() = runTest {
        val first = workouts.startSession(NOW, null, WORKOUT)
        workouts.finishSession(first, NOW.plusSeconds(60))
        workouts.startSession(NOW.plusSeconds(90), null, WORKOUT)

        assertEquals(listOf(NOW), workouts.finishedStarts.first())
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
        val set = performedSet(workouts.startSession(NOW, null, WORKOUT), CUSTOM_EXERCISE.id)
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
        val session = workouts.startSession(NOW.minusSeconds(100), null, WORKOUT)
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
        val checkIn = checkIns.add(FIX, PHOTO)
        val id = workouts.startSession(NOW, checkIn, WORKOUT)

        assertEquals(id, workouts.startSession(NOW.plusSeconds(1), null, WORKOUT))
        assertEquals(WorkoutSession(id, NOW, checkInId = checkIn, title = WORKOUT.title, exercises = WORKOUT.exercises), workouts.activeSession.first())

        workouts.finishSession(id, NOW.plusSeconds(3600))
        assertNull(workouts.activeSession.first())
        assertTrue(workouts.startSession(NOW.plusSeconds(7200), null, WORKOUT) != id)
    }

    @Test
    fun `a clock moving backwards cannot corrupt a session`() = runTest {
        val id = workouts.startSession(NOW, null, WORKOUT)

        workouts.finishSession(id, NOW.minusSeconds(3600))

        assertEquals(NOW, database.workouts().getSessions().single().session.endedAt)
    }

    @Test
    fun `check-ins are listed newest first with their photos`() = runTest {
        val oldId = checkIns.add(FIX.copy(capturedAt = NOW.minusSeconds(86_400)), PHOTO)
        val newId = checkIns.add(FIX, PHOTO)

        val stored = checkIns.checkIns.first()
        assertEquals(listOf(newId, oldId), stored.map { it.id })
        assertEquals(FIX.point, stored.first().point)
        stored.forEach { assertArrayEquals(PHOTO, checkIns.photoOf(it).readBytes()) }
    }

    @Test
    fun `deleting a check-in removes its photo but not the session`() = runTest {
        val session = workouts.startSession(NOW, checkIns.add(FIX, PHOTO), WORKOUT)
        val checkIn = checkIns.checkIns.first().single()

        checkIns.delete(checkIn)

        assertFalse(checkIns.photoOf(checkIn).exists())
        assertEquals(emptyList<String>(), folder.list()!!.toList())
        val active = workouts.activeSession.first()!!
        assertEquals(session, active.id)
        assertNull(active.checkInId)
    }

    @Test
    fun `the plan of a session can change without touching the routine`() = runTest {
        val routine = routines.save(Routine("Torso", WORKOUT.exercises))
        val session = workouts.startSession(NOW, null, WORKOUT)
        val changed = listOf(routineExercise("plank")) + WORKOUT.exercises

        workouts.updateExercises(session, changed)

        assertEquals(changed, workouts.activeSession.first()!!.exercises)
        assertEquals(WORKOUT.exercises, routines.routines.first().single { it.id == routine }.exercises)
    }

    @Test
    fun `undo removes only the last set of that exercise`() = runTest {
        val session = workouts.startSession(NOW, null, WORKOUT)
        val first = performedSet(session)
        val other = performedSet(session, "back_squat", at = NOW.plusSeconds(2))
        workouts.add(listOf(first, performedSet(session, at = NOW.plusSeconds(1)), other))

        workouts.deleteLastSet(session, "bench_press")

        assertEquals(listOf(first, other), workouts.setsSince(NOW).first())
    }

    @Test
    fun `discarding a session deletes its sets`() = runTest {
        val session = workouts.startSession(NOW, null, WORKOUT)
        workouts.add(listOf(performedSet(session)))

        workouts.discardSession(session)

        assertNull(workouts.activeSession.first())
        assertTrue(workouts.setsSince(NOW).first().isEmpty())
    }

    @Test
    fun `only finished sessions with a check-in count as verified`() = runTest {
        val checkIn = checkIns.add(FIX, PHOTO)
        val verified = workouts.startSession(NOW, checkIn, WORKOUT)
        assertEquals(emptyList<Any>(), workouts.verifiedStarts.first())
        workouts.finishSession(verified, NOW.plusSeconds(60))
        workouts.finishSession(workouts.startSession(NOW.plusSeconds(100), null, WORKOUT), NOW.plusSeconds(200))

        assertEquals(listOf(NOW), workouts.verifiedStarts.first())
    }

    @Test
    fun `a finished session comes back whole, and only when finished`() = runTest {
        val id = workouts.startSession(NOW, checkIns.add(FIX, PHOTO), WORKOUT)
        workouts.add(listOf(performedSet(id, at = NOW.plusSeconds(20)), performedSet(id, "back_squat", NOW.plusSeconds(10))))
        assertEquals(null, workouts.finishedSession(id))
        workouts.finishSession(id, NOW.plusSeconds(60))

        val finished = workouts.finishedSession(id)!!

        assertEquals(listOf("back_squat", "bench_press"), finished.sets.map { it.exerciseId })
        assertEquals(GYM, finished.checkIn?.point)
        assertEquals("Torso", finished.session.title)
        assertEquals(listOf(performedSet(id, at = NOW.plusSeconds(20))), workouts.setsOf("bench_press"))
        assertEquals(null, workouts.finishedSession(id + 1))
    }

    @Test
    fun `the history before a session has only earlier sets of its exercises`() = runTest {
        val earlier = workouts.startSession(NOW, null, WORKOUT)
        val old = listOf(performedSet(earlier, at = NOW), performedSet(earlier, "back_squat", NOW.plusSeconds(5)))
        workouts.add(old + performedSet(earlier, "deadlift", NOW.plusSeconds(6)) + performedSet(earlier, at = NOW.plusSeconds(500)))
        workouts.finishSession(earlier, NOW.plusSeconds(60))
        val id = workouts.startSession(NOW.plusSeconds(100), null, WORKOUT)
        workouts.add(listOf(performedSet(id, at = NOW.plusSeconds(99)), performedSet(id, at = NOW.plusSeconds(120))))

        val session = workouts.activeSession.first()!!

        assertEquals(old, workouts.setsBefore(session, setOf("bench_press", "back_squat")))
        assertEquals(emptyList<Any>(), workouts.setsBefore(session, emptySet()))
    }

    /** A year of training has thousands of sets, and these run on every set of a session. */
    @Test
    fun `the queries of the history never read the whole table`() = runTest {
        val db = database.openHelper.readableDatabase
        listOf(
            "SELECT * FROM performed_sets WHERE exercise_id = 'a' ORDER BY completed_at, id" to true,
            "SELECT * FROM performed_sets WHERE exercise_id IN ('a', 'b') AND completed_at < 5 AND session_id != 3" to false,
            "SELECT * FROM workout_sessions WHERE ended_at IS NULL ORDER BY started_at DESC LIMIT 1" to true,
        ).forEach { (sql, isOrdered) ->
            val plan = db.query("EXPLAIN QUERY PLAN $sql").use { rows ->
                buildList { while (rows.moveToNext()) add(rows.getString(rows.getColumnIndexOrThrow("detail"))) }
            }
            assertTrue("$sql: $plan", plan.first().startsWith("SEARCH") && plan.none { "SCAN" in it })
            if (isOrdered) assertTrue("$sql: $plan", plan.none { "TEMP B-TREE" in it })
        }
    }
}
