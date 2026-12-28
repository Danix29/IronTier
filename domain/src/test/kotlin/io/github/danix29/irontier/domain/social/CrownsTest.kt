package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.set
import io.github.danix29.irontier.domain.tier.StrengthIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CrownsTest {
    private val catalog = ExerciseCatalog.exercises.associateBy { it.id }
    private val bench = catalog.getValue("bench_press")

    private fun best(vararg sets: PerformedSet, sex: BiologicalSex = BiologicalSex.MALE) =
        StrengthRecord.best(sets.toList(), catalog, sex)

    @Test
    fun `every crown exercise is a loaded compound lift of the catalogue`() {
        assertTrue(CROWN_EXERCISES.isNotEmpty())
        for (id in CROWN_EXERCISES) {
            val exercise = catalog.getValue(id)
            assertEquals(Mechanic.COMPOUND, exercise.mechanic, id)
            assertTrue(exercise.standard is StrengthStandard.RelativeLoad, id)
        }
    }

    @Test
    fun `keeps the best relative strength of each exercise`() {
        val light = set(bench, weightKg = 80.0, reps = 5, at = daysAgo(1))
        val heavy = set(bench, weightKg = 100.0, reps = 5, at = daysAgo(9))

        val record = best(light, heavy).single()

        assertEquals(StrengthRecord("bench_press", StrengthIndex.of(heavy, bench, BiologicalSex.MALE)!!, daysAgo(9)), record)
    }

    @Test
    fun `a repeated mark keeps its first date`() {
        val first = set(bench, weightKg = 100.0, reps = 5, at = daysAgo(9))
        val again = set(bench, weightKg = 100.0, reps = 5, at = daysAgo(1))

        assertEquals(daysAgo(9), best(again, first).single().achievedAt)
    }

    @Test
    fun `other exercises have no record`() {
        assertEquals(emptyList<StrengthRecord>(), best(set(BENCH, weightKg = 100.0, reps = 5)))
        assertEquals(emptyList<StrengthRecord>(), best(set(catalog.getValue("push_up"), reps = 30)))
    }

    @Test
    fun `a lighter lifter can take the crown with fewer kilos`() {
        val light = best(set(bench, weightKg = 80.0, reps = 5, bodyWeightKg = 60.0))
        val heavy = best(set(bench, weightKg = 90.0, reps = 5, bodyWeightKg = 100.0))

        val crown = crownsOf(listOf(Contender("a", "Ana", light), Contender("b", "Luis", heavy))).single()

        assertEquals("a", crown.leader.id)
        assertEquals(listOf("a", "b"), crown.ranking.map { it.id })
    }

    @Test
    fun `the first to reach a mark keeps the crown in a tie`() {
        val crown = crownsOf(
            listOf(
                Contender("late", "Ana", listOf(StrengthRecord("back_squat", 0.8, daysAgo(1)))),
                Contender("early", "Luis", listOf(StrengthRecord("back_squat", 0.8, daysAgo(5)))),
            ),
        ).single()

        assertEquals("early", crown.leader.id)
    }

    @Test
    fun `crowns follow the order of the exercises and skip those without marks`() {
        val records = CROWN_EXERCISES.reversed().take(2).map { StrengthRecord(it, 0.5, NOW) }

        val crowns = crownsOf(listOf(Contender("a", "Ana", records), Contender("b", "Luis", emptyList())))

        assertEquals(CROWN_EXERCISES.takeLast(2), crowns.map { it.exerciseId })
        assertEquals(listOf("a"), crowns.first().ranking.map { it.id })
    }

    @Test
    fun `without marks there are no crowns`() {
        assertEquals(emptyList<Crown>(), crownsOf(emptyList()))
        assertNull(crownsOf(listOf(Contender("a", "Ana", emptyList()))).firstOrNull())
    }
}
