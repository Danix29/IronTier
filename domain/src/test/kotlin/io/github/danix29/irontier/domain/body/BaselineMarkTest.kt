package io.github.danix29.irontier.domain.body

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.tier.StrengthIndex
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class BaselineMarkTest {
    private val catalog = ExerciseCatalog.exercises.associateBy { it.id }
    private val profile = profile(weightKg = 80.0)

    private fun index(mark: BaselineMark) = BaselineEvaluator.strengthIndex(mark, catalog.getValue(mark.exerciseId), profile)
    private fun pushUps(variant: CalisthenicsVariant, reps: Int, kg: Double = 0.0) =
        BaselineMark("push_up", NOW, weightKg = kg, reps = reps, variant = variant)

    @Test
    fun `a barbell mark is worth the same as the set it describes`() {
        val bench = catalog.getValue("bench_press")
        val expected = StrengthIndex.of(set(bench, weightKg = 100.0, reps = 5), bench, profile.sex)!!
        assertEquals(expected, index(BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 5))!!, 1e-9)
    }

    @Test
    fun `strict repetitions keep their number and other variants are converted by their load`() {
        assertEquals(0.5, index(pushUps(CalisthenicsVariant.PUSH_UP_FULL, 30))!!, 1e-9)
        val byDifficulty = listOf(
            CalisthenicsVariant.PUSH_UP_KNEES,
            CalisthenicsVariant.PUSH_UP_INCLINE,
            CalisthenicsVariant.PUSH_UP_FULL,
            CalisthenicsVariant.PUSH_UP_DIAMOND,
            CalisthenicsVariant.PUSH_UP_DECLINE,
            CalisthenicsVariant.PUSH_UP_ARCHER,
        ).map { index(pushUps(it, 20))!! }
        assertEquals(byDifficulty.sorted(), byDifficulty)
        assertTrue(index(pushUps(CalisthenicsVariant.PUSH_UP_WEIGHTED, 20, kg = 20.0))!! > index(pushUps(CalisthenicsVariant.PUSH_UP_FULL, 20))!!)
    }

    @Test
    fun `assistance is discounted and never gives a negative load`() {
        fun pullUp(variant: CalisthenicsVariant, kg: Double) = BaselineMark("pull_up", NOW, kg, reps = 5, variant = variant)
        val strict = index(pullUp(CalisthenicsVariant.PULL_UP_STRICT, 0.0))!!
        val assisted = index(pullUp(CalisthenicsVariant.PULL_UP_ASSISTED, 40.0))!!
        assertEquals(strict / 2, assisted, 1e-9)
        assertEquals(0.0, index(pullUp(CalisthenicsVariant.PULL_UP_ASSISTED, 200.0))!!, 1e-9)
    }

    @Test
    fun `a pistol squat is worth more than a bulgarian one and the plank counts seconds`() {
        fun leg(variant: CalisthenicsVariant) = index(BaselineMark("split_squat", NOW, reps = 10, variant = variant))!!
        assertTrue(leg(CalisthenicsVariant.PISTOL_SQUAT) > leg(CalisthenicsVariant.BULGARIAN_SQUAT))
        assertEquals(0.5, index(BaselineMark("plank", NOW, durationSeconds = 150))!!, 1e-9)
    }

    @Test
    fun `marks without a standard have no index`() {
        assertNull(index(BaselineMark("lat_pulldown", NOW, weightKg = 60.0, reps = 8)))
        assertNull(index(BaselineMark("plank", NOW, reps = 3)))
    }

    @Test
    fun `invalid marks are rejected`() {
        assertThrows<IllegalArgumentException> { BaselineMark("bench_press", NOW, weightKg = 100.0) }
        assertThrows<IllegalArgumentException> { BaselineMark("bench_press", NOW, weightKg = -1.0, reps = 1) }
        assertThrows<IllegalArgumentException> { BaselineMark("dip", NOW, reps = 5, variant = CalisthenicsVariant.PULL_UP_STRICT) }
    }

    @Test
    fun `marks rank muscles from the first day without counting as training`() {
        val marks = listOf(BaselineMark("bench_press", daysAgo(1), weightKg = 100.0, reps = 5))
        val report = TierCalculator().evaluate(profile.sex, emptyList(), catalog, NOW, BaselineEvaluator.strengths(marks, catalog, profile, NOW))
        val chest = report.muscles.getValue(MuscleGroup.CHEST)
        assertTrue(chest.rank.tier > Tier.BRONZE)
        assertEquals(0.0, chest.weeklySets)
        assertEquals(Tier.UNRANKED, report.muscles.getValue(MuscleGroup.CALVES).rank.tier)
    }

    @Test
    fun `a mark expires like any other lift`() {
        val old = listOf(BaselineMark("bench_press", daysAgo(100), weightKg = 100.0, reps = 5))
        assertTrue(BaselineEvaluator.strengths(old, catalog, profile, NOW).isEmpty())
    }

    @Test
    fun `a better set replaces the mark`() {
        val bench = catalog.getValue("bench_press")
        val marks = BaselineEvaluator.strengths(listOf(BaselineMark("bench_press", NOW, 60.0, 5)), catalog, profile, NOW)
        val sets = listOf(set(bench, weightKg = 100.0, reps = 5, at = daysAgo(1)))
        val best = TierCalculator().evaluate(profile.sex, sets, catalog, NOW, marks).muscles.getValue(MuscleGroup.CHEST)
        assertEquals(StrengthIndex.of(sets.single(), bench, profile.sex)!!, best.strengthIndex!!, 1e-9)
    }
}
