package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.EXERCISES
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.PLANK
import io.github.danix29.irontier.domain.PULL_UP
import io.github.danix29.irontier.domain.hoursAgo
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class GhostTest {
    private fun ghostOf(vararg sets: PerformedSet) = GhostWorkout.of("Torso", NOW, sets.toList(), EXERCISES)

    @Test
    fun `keeps every set of each exercise in the order it was done`() {
        val ghost = ghostOf(
            set(PULL_UP, reps = 8, at = hoursAgo(1)),
            set(BENCH, weightKg = 82.5, reps = 6, rir = 1, at = hoursAgo(2)),
            set(BENCH, weightKg = 80.0, reps = 8, rir = 2, at = hoursAgo(3)),
        )

        assertEquals(listOf("bench", "pull_up"), ghost.exercises.map { it.exerciseId })
        assertEquals("Press de banca", ghost.exercises.first().name)
        assertEquals(listOf(80.0, 82.5), ghost.exercises.first().sets.map { it.weightKg })
        assertEquals(listOf(2, 1), ghost.exercises.first().sets.map { it.rir })
    }

    @Test
    fun `carries the estimated maximum of external loads`() {
        val ghost = ghostOf(set(BENCH, weightKg = 80.0, reps = 8, rir = 2))

        assertEquals(80.0 * (1 + 10 / 30.0), ghost.reference("bench", 0)!!.oneRepMaxKg!!, 1e-9)
    }

    @Test
    fun `never carries a maximum that would reveal the body weight`() {
        val ghost = ghostOf(set(PULL_UP, weightKg = 10.0, reps = 8, bodyWeightKg = 93.0))

        assertNull(ghost.reference("pull_up", 0)!!.oneRepMaxKg)
    }

    @Test
    fun `holds have no maximum`() {
        assertNull(ghostOf(set(PLANK, seconds = 60)).reference("plank", 0)!!.oneRepMaxKg)
    }

    @Test
    fun `sets of exercises that no longer exist are left out`() {
        val unknown = set(BENCH, weightKg = 80.0, reps = 8).copy(exerciseId = "deleted")

        assertEquals(emptyList<GhostExercise>(), ghostOf(unknown).exercises)
    }

    @Test
    fun `there is no reference beyond what the ghost did`() {
        val ghost = ghostOf(set(BENCH, weightKg = 80.0, reps = 8))

        assertNull(ghost.reference("bench", 1))
        assertNull(ghost.reference("pull_up", 0))
        assertNull(ghost.race("bench", 1, set(BENCH, weightKg = 80.0, reps = 8)))
    }

    private fun race(ghost: PerformedSet, mine: PerformedSet) = ghostOf(ghost).race(mine.exerciseId, 0, mine)!!

    @Test
    fun `shows the live difference in load and repetitions`() {
        val delta = race(set(BENCH, weightKg = 80.0, reps = 8), mine = set(BENCH, weightKg = 82.5, reps = 9))

        assertEquals(2.5, delta.weightKg, 1e-9)
        assertEquals(1, delta.reps)
        assertEquals(GhostLead.AHEAD, delta.lead)
    }

    @Test
    fun `the estimated maximum decides when load and repetitions disagree`() {
        // 100 x 5 estimates 116.7 kg and 90 x 10 estimates 120 kg.
        val delta = race(set(BENCH, weightKg = 100.0, reps = 5), mine = set(BENCH, weightKg = 90.0, reps = 10))

        assertEquals(-10.0, delta.weightKg, 1e-9)
        assertEquals(GhostLead.AHEAD, delta.lead)
    }

    @Test
    fun `identical sets are level`() {
        assertEquals(GhostLead.LEVEL, race(set(BENCH, weightKg = 80.0, reps = 8), set(BENCH, weightKg = 80.0, reps = 8)).lead)
    }

    @Test
    fun `body weight exercises compare added load first and then repetitions`() {
        val ghost = set(PULL_UP, reps = 8, bodyWeightKg = 100.0)

        assertEquals(GhostLead.BEHIND, race(ghost, set(PULL_UP, reps = 7, bodyWeightKg = 60.0)).lead)
        assertEquals(GhostLead.AHEAD, race(ghost, set(PULL_UP, weightKg = 5.0, reps = 6)).lead)
    }

    @Test
    fun `holds compare time`() {
        val delta = race(set(PLANK, seconds = 60), mine = set(PLANK, seconds = 45))

        assertEquals(-15, delta.seconds)
        assertEquals(GhostLead.BEHIND, delta.lead)
    }
}
