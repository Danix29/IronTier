package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.InMemoryStore
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FindSubstitutesTest {
    private val clock = Clock.fixed(NOW, ZoneId.of("Europe/Madrid"))
    private val bench = RoutineExercise("bench_press", 4, SetTarget(6..8, 2), 180, weightKg = 80.0)
    private val row = RoutineExercise("barbell_row", 3, SetTarget(8..12, 2), 120)

    private fun find(store: InMemoryStore) = FindSubstitutes(
        LoadCoachContext(store, store, store, store, store, store, store, store, RecoveryCalculator(), clock, clock.zone),
    )

    @Test
    fun `equivalents share the movement, are not in the session and bring their own load`() = runTest {
        val store = InMemoryStore(profile(), ExerciseCatalog.exercises)
        store.saveMark(BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 1))
        val taken = RoutineExercise("dumbbell_bench_press", 3, SetTarget(8..12, 2), 120)

        val found = find(store)(bench, listOf(bench, taken))

        assertTrue(found.isNotEmpty())
        assertTrue(found.none { it.exercise.id == "dumbbell_bench_press" || it.exercise.id == "bench_press" })
        val pattern = ExerciseTraits.of(ExerciseCatalog.exercises.single { it.id == "bench_press" }).pattern
        assertTrue(found.all { it.traits.pattern == pattern && it.sets == 4 })
        assertNotNull(found.first { it.traits.ratio != null }.loadKg)
    }

    @Test
    fun `an equivalent on the same busy station is no help`() = runTest {
        val squat = RoutineExercise("back_squat", 3, SetTarget(6..8, 2), 180)
        val found = find(InMemoryStore(profile(), ExerciseCatalog.exercises))(squat, listOf(squat))

        assertTrue(found.isNotEmpty())
        assertTrue(found.none { it.traits.station == Station.RACK })
    }

    @Test
    fun `without a profile or a known exercise there is nothing to offer`() = runTest {
        assertTrue(find(InMemoryStore(null, ExerciseCatalog.exercises))(bench, listOf(bench)).isEmpty())
        val store = InMemoryStore(profile(), ExerciseCatalog.exercises)
        assertTrue(find(store)(bench.copy(exerciseId = "gone"), emptyList()).isEmpty())
    }

    @Test
    fun `an untouched exercise is replaced whole`() {
        assertEquals(listOf(row, row), listOf(bench, row).substitute(0, done = 0, other = row))
    }

    @Test
    fun `sets already done stay and only the rest changes`() {
        val other = row.copy(sets = 4)
        assertEquals(
            listOf(bench.copy(sets = 1), other.copy(sets = 3), row),
            listOf(bench, row).substitute(0, done = 1, other = other),
        )
    }

    @Test
    fun `a finished exercise does not change`() {
        assertEquals(listOf(bench, row), listOf(bench, row).substitute(0, done = 4, other = row))
    }
}
