package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.recovery.RecoveryStatus
import io.github.danix29.irontier.domain.tier.MuscleTier
import io.github.danix29.irontier.domain.tier.TierRank
import io.github.danix29.irontier.domain.tier.TierReport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AdherenceCoachTest {
    private val low = TodayState(readiness = Readiness.LOW)

    @Test
    fun `R071 five days away or a bad day offer a minimum session`() {
        assertTrue(AdherenceCoach.suggestsMinimum(context(history = session("bench_press", 6, 60.0))))
        assertTrue(AdherenceCoach.suggestsMinimum(context(today = low)))
        assertFalse(AdherenceCoach.suggestsMinimum(context(history = session("bench_press", 2, 60.0))))
        assertFalse(AdherenceCoach.suggestsMinimum(context()))
        val minimum = AdherenceCoach.minimum(items("bench_press", "cable_fly", "barbell_row", "overhead_press", "lat_pulldown"))
        assertEquals(listOf("bench_press", "barbell_row", "overhead_press"), minimum.ids())
        assertTrue(minimum.all { it.sets <= 3 })
    }

    @Test
    fun `R072 what the user already does stays during the block`() {
        val phase = BlockPhase(2, 5, block = 0, isReturn = false)
        val practised = context(history = session("machine_chest_press", 3, 50.0) + session("machine_chest_press", 6, 50.0))
        assertEquals(listOf("machine_chest_press"), AdherenceCoach.stabilize(items("dumbbell_bench_press"), phase, practised).ids())
        val both = context(history = practised.history + session("dumbbell_bench_press", 3, 50.0))
        assertEquals(listOf("dumbbell_bench_press"), AdherenceCoach.stabilize(items("dumbbell_bench_press"), phase, both).ids())
    }

    @Test
    fun `R073 a new block changes the accessories and keeps the compounds`() {
        val second = BlockPhase(1, 5, block = 1, isReturn = false)
        val rotated = AdherenceCoach.stabilize(items("bench_press", "dumbbell_curl"), second, context())
        assertEquals("bench_press", rotated[0].exercise.id)
        assertNotEquals("dumbbell_curl", rotated[1].exercise.id)
        assertEquals(item("dumbbell_curl").traits.pattern, rotated[1].traits.pattern)
    }

    @Test
    fun `R074 four sessions without progress propose a variation`() {
        val stuck = (1..5).flatMap { session("bench_press", it * 3, 60.0, 8) }
        assertTrue(AdherenceCoach.encourage(item("bench_press"), context(history = stuck)).notes.any { it.rule == "R074" })
        val better = stuck + session("bench_press", 1, 62.5, 8)
        assertFalse(AdherenceCoach.encourage(item("bench_press"), context(history = better)).notes.any { it.rule == "R074" })
    }

    @Test
    fun `R075 the closest promotion is the muscle with most progress`() {
        val scores = MuscleGroup.entries.associateWith { MuscleTier(TierRank.ofScore(0.51), 0.51, 10.0, 1.0) } +
            (MuscleGroup.LATS to MuscleTier(TierRank.ofScore(0.62), 0.62, 10.0, 1.0)) +
            (MuscleGroup.CHEST to MuscleTier(TierRank.UNRANKED, null, 0.0, 0.0))
        assertEquals(MuscleGroup.LATS, AdherenceCoach.closestPromotion(TierReport(TierRank.UNRANKED, scores)))
        assertNull(AdherenceCoach.closestPromotion(TierReport(TierRank.UNRANKED, emptyMap())))
    }

    @Test
    fun `R076 the goal is one repetition more than last time`() {
        val context = context(history = session("bench_press", 3, 60.0, 8))
        val note = AdherenceCoach.encourage(LoadMath.assign(item("bench_press"), context), context).notes.single { it.rule == "R076" }
        assertTrue("60 kg × 8" in note.text && "9" in note.text, note.text)
        assertTrue(AdherenceCoach.encourage(item("bench_press"), context()).notes.none { it.rule == "R076" })
    }

    @Test
    fun `R077 a bad day starts with the most practised exercise`() {
        val history = (1..4).flatMap { session("lat_pulldown", it * 3, 50.0) }
        val order = BalanceEngine.order(items("bench_press", "lat_pulldown"), context(history = history, today = low))
        assertEquals("lat_pulldown", order.first().exercise.id)
    }

    @Test
    fun `R078 among rested muscles the ones left behind go first`() {
        fun rested(days: Int) = MuscleRecovery(0.0, RecoveryStatus.RECOVERED, daysAgo(days), 0.0)
        val days = listOf(setOf(MuscleGroup.CHEST), setOf(MuscleGroup.QUADS), setOf(MuscleGroup.LATS))
        val recovery = mapOf(MuscleGroup.CHEST to rested(4), MuscleGroup.QUADS to rested(9))
        assertEquals(1, AdherenceCoach.nextDay(days, recovery + (MuscleGroup.LATS to rested(5)), NOW))
        val tired = recovery + (MuscleGroup.QUADS to MuscleRecovery(0.8, RecoveryStatus.FATIGUED, daysAgo(9), 20.0))
        assertEquals(0, AdherenceCoach.nextDay(days.take(2), tired, NOW))
        assertEquals(0, AdherenceCoach.nextDay(days, emptyMap(), NOW))
        assertNull(AdherenceCoach.nextDay(emptyList(), recovery, NOW))
    }

    @Test
    fun `R079 the session ends with an accessory`() {
        val order = BalanceEngine.order(items("cable_fly", "bench_press", "barbell_row", "leg_press"), context())
        assertEquals(Mechanic.ISOLATION, order.last().exercise.mechanic)
    }

    @Test
    fun `R080 no session passes eight exercises or ninety minutes`() {
        val long = List(10) { item(CATALOG.keys.elementAt(it), 5).copy(restSeconds = 240, tempo = Tempo(4, 1, 1, 1)) }
        val fitted = GymLogistics.fit(long, null, 600, context())
        assertTrue(fitted.size <= 8)
        assertTrue(GymLogistics.time(fitted, 600, context()).totalSeconds <= 90 * 60)
    }
}
