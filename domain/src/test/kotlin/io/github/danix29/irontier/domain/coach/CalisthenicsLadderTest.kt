package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.CalisthenicsVariant
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.SetTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CalisthenicsLadderTest {
    private val advanced = profile(experience = ExperienceLevel.ADVANCED)
    private fun mark(id: String, reps: Int, variant: CalisthenicsVariant? = null, kg: Double = 0.0) =
        context(advanced, marks = listOf(BaselineMark(id, NOW, kg, reps, variant = variant)))
    private fun step(id: String, context: CoachContext, target: SetTarget = SetTarget(6..10, 2)) =
        CalisthenicsLadder.step(item(id, target = target), context)

    @Test
    fun `R081 the push-up variant follows the maximum repetitions`() {
        val steps = listOf(3, 8, 15, 26, 35, 45).map { step("push_up", mark("push_up", it)).exercise.id }
        assertEquals(
            listOf("knee_push_up", "incline_push_up", "push_up", "diamond_push_up", "decline_push_up", "archer_push_up"),
            steps,
        )
        assertEquals("push_up", step("push_up", context()).exercise.id)
    }

    @Test
    fun `R082 without a strict pull-up the assisted one takes its place`() {
        assertEquals("assisted_pull_up", step("pull_up", mark("pull_up", 5, CalisthenicsVariant.PULL_UP_ASSISTED, 40.0)).exercise.id)
        assertEquals("pull_up", step("pull_up", mark("pull_up", 6)).exercise.id)
    }

    @Test
    fun `R083 dips follow the same ladder`() {
        assertEquals("assisted_dip", step("dip", mark("dip", 5, CalisthenicsVariant.DIP_ASSISTED, 30.0)).exercise.id)
        assertEquals("dip", step("dip", mark("dip", 9)).exercise.id)
        assertTrue(CalisthenicsLadder.extraLoadKg(item("dip"), mark("dip", 20)) > 0)
    }

    @Test
    fun `R084 the leg ladder goes from the split squat to the pistol`() {
        assertEquals("split_squat", step("split_squat", mark("split_squat", 15)).exercise.id)
        assertEquals("bulgarian_split_squat", step("split_squat", mark("split_squat", 30)).exercise.id)
        assertEquals("pistol_squat", step("split_squat", mark("split_squat", 5, CalisthenicsVariant.PISTOL_SQUAT)).exercise.id)
    }

    @Test
    fun `R085 three repetitions over the range turn into added weight`() {
        fun extra(reps: Int) = CalisthenicsLadder.extraLoadKg(item("pull_up", target = SetTarget(6..10, 2)), context(history = session("pull_up", 3, reps = reps, rir = 0)))
        assertEquals(0.0, extra(12))
        assertTrue(extra(15) in 2.5..20.0, "${extra(15)}")
    }

    @Test
    fun `R086 a low maximum works at seventy percent`() {
        val pullUp = step("pull_up", mark("pull_up", 6))
        assertEquals(4..5, pullUp.target.range)
        assertEquals(6..10, step("pull_up", mark("pull_up", 12)).target.range)
    }

    @Test
    fun `R087 body weight counts as load according to the variant`() {
        fun load(id: String, extra: Double = 0.0) = CalisthenicsLadder.effectiveLoadKg(CATALOG.getValue(id), 80.0, extra)
        assertEquals(51.2, load("push_up"), 1e-9)
        assertEquals(39.2, load("knee_push_up"), 1e-9)
        assertEquals(90.0, load("pull_up", 10.0), 1e-9)
    }

    @Test
    fun `R088 filling the range takes five kilos of assistance away`() {
        // 80 kg of body weight: lifting 50 is 30 of assistance.
        val context = context(history = session("assisted_pull_up", 3, 50.0, 10))
        val next = LoadMath.assign(item("assisted_pull_up", target = SetTarget(6..10, 2)), context)
        assertEquals(55.0, next.loadKg)
        assertEquals(25.0, CalisthenicsLadder.assistanceKg(next, context))
    }

    @Test
    fun `R089 past ninety seconds the plank gets harder instead of longer`() {
        fun plank(seconds: Int) = CalisthenicsLadder.step(item("plank"), context(history = session("plank", 3, seconds = seconds)))
        assertTrue(plank(95).notes.any { it.rule == "R089" })
        assertFalse(plank(60).notes.any { it.rule == "R089" })
    }

    @Test
    fun `R090 hard pull-ups go before heavier barbell work`() {
        val order = BalanceEngine.order(items("deadlift", "pull_up"), mark("pull_up", 4))
        assertEquals("pull_up", order.first().exercise.id)
        assertEquals("deadlift", BalanceEngine.order(items("deadlift", "pull_up"), mark("pull_up", 12)).first().exercise.id)
    }
}
