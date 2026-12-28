package io.github.danix29.irontier.domain.nutrition

import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.TODAY
import io.github.danix29.irontier.domain.profile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class NutritionCalculatorTest {
    private fun calculate(profile: UserProfile) = NutritionCalculator().calculate(profile, TODAY)

    @Test
    fun `computes the Mifflin-St Jeor basal rate for each sex`() {
        assertEquals(1805, calculate(profile(sex = BiologicalSex.MALE)).bmrKcal)
        assertEquals(1639, calculate(profile(sex = BiologicalSex.FEMALE)).bmrKcal)
    }

    @Test
    fun `total expenditure applies the activity factor`() {
        assertEquals(2166, calculate(profile(activity = ActivityLevel.SEDENTARY)).tdeeKcal)
        assertEquals(2798, calculate(profile(activity = ActivityLevel.MODERATE)).tdeeKcal)
    }

    @Test
    fun `each goal sets its energy balance`() {
        assertEquals(3078, calculate(profile(goal = TrainingGoal.HYPERTROPHY)).targetKcal)
        assertEquals(2938, calculate(profile(goal = TrainingGoal.STRENGTH)).targetKcal)
        assertEquals(2518, calculate(profile(goal = TrainingGoal.RECOMPOSITION)).targetKcal)
    }

    @Test
    fun `protein follows body weight and rises in a deficit`() {
        assertEquals(GramRange(128, 176), calculate(profile(goal = TrainingGoal.HYPERTROPHY)).protein)
        assertEquals(GramRange(144, 192), calculate(profile(goal = TrainingGoal.RECOMPOSITION)).protein)
    }

    @Test
    fun `protein does not scale with the excess weight of obesity`() {
        val atLimit = calculate(profile(weightKg = 97.2)).protein.min
        val obese = calculate(profile(weightKg = 150.0)).protein.min

        assertEquals(156, atLimit)
        assertEquals(177, obese)
    }

    @Test
    fun `minors never get a calorie deficit`() {
        val minor = calculate(profile(ageYears = 17, goal = TrainingGoal.RECOMPOSITION))
        val adult = calculate(profile(ageYears = 18, goal = TrainingGoal.RECOMPOSITION))

        assertEquals(minor.tdeeKcal, minor.targetKcal)
        assertEquals(SafetyAdjustment.NO_DEFICIT_UNDER_18, minor.safetyAdjustment)
        assertTrue(adult.targetKcal < adult.tdeeKcal)
        assertNull(adult.safetyAdjustment)
    }

    @Test
    fun `underweight users never get a calorie deficit`() {
        val plan = calculate(profile(weightKg = 55.0, goal = TrainingGoal.RECOMPOSITION))

        assertEquals(plan.tdeeKcal, plan.targetKcal)
        assertEquals(SafetyAdjustment.NO_DEFICIT_UNDERWEIGHT, plan.safetyAdjustment)
    }

    @Test
    fun `a deficit stops at the calorie floor`() {
        val plan = calculate(
            profile(BiologicalSex.FEMALE, 45, 48.0, 155.0, goal = TrainingGoal.RECOMPOSITION, activity = ActivityLevel.SEDENTARY),
        )

        assertEquals(1275, plan.tdeeKcal)
        assertEquals(1200, plan.targetKcal)
        assertEquals(SafetyAdjustment.DEFICIT_LIMITED, plan.safetyAdjustment)
    }

    @Test
    fun `there is no deficit when expenditure is already below the floor`() {
        val plan = calculate(
            profile(BiologicalSex.FEMALE, 60, 45.0, 150.0, goal = TrainingGoal.RECOMPOSITION, activity = ActivityLevel.SEDENTARY),
        )

        assertEquals(plan.tdeeKcal, plan.targetKcal)
        assertEquals(SafetyAdjustment.DEFICIT_LIMITED, plan.safetyAdjustment)
    }

    @ParameterizedTest
    @ValueSource(ints = [13, 101, -1])
    fun `rejects unsupported ages`(age: Int) {
        assertThrows<IllegalArgumentException> { calculate(profile(ageYears = age)) }
    }

    @Test
    fun `the deficit is unlocked on the eighteenth birthday`() {
        val base = profile(goal = TrainingGoal.RECOMPOSITION)

        val dayBefore = calculate(base.copy(birthDate = TODAY.minusYears(18).plusDays(1)))
        val birthday = calculate(base.copy(birthDate = TODAY.minusYears(18)))

        assertEquals(SafetyAdjustment.NO_DEFICIT_UNDER_18, dayBefore.safetyAdjustment)
        assertNull(birthday.safetyAdjustment)
    }

    @Test
    fun `a surplus needs no safety adjustment`() {
        assertNull(calculate(profile(ageYears = 16, goal = TrainingGoal.HYPERTROPHY)).safetyAdjustment)
    }

    @Test
    fun `macros are consistent for every supported profile`() {
        for (sex in BiologicalSex.entries) for (goal in TrainingGoal.entries) for (activity in ActivityLevel.entries)
            for (age in listOf(14, 17, 30, 65, 100)) for (weight in listOf(30.0, 60.0, 100.0, 180.0, 300.0))
                for (height in listOf(120.0, 160.0, 200.0, 230.0)) {
                    val profile = profile(sex, age, weight, height, goal = goal, activity = activity)
                    val plan = calculate(profile)
                    val floor = plan.protein.min * 4 + plan.fat.min * 9

                    assertTrue(plan.bmrKcal > 0, "bmr $profile")
                    assertTrue(floor <= plan.targetKcal, "minimum macros exceed calories: $plan $profile")
                    for (range in listOf(plan.protein, plan.fat, plan.carbs)) {
                        assertTrue(range.min in 0..range.max, "range $range $profile")
                    }
                    assertEquals(plan.targetKcal.toDouble(), floor + plan.carbs.max * 4.0, 10.0, "energy balance $profile")
                }
    }

    @Test
    fun `fat never drops below the hormonal minimum`() {
        val plan = calculate(profile(goal = TrainingGoal.RECOMPOSITION, activity = ActivityLevel.SEDENTARY))

        assertTrue(plan.fat.min >= 64)
        assertTrue(plan.fat.min * 9 >= plan.targetKcal * 0.2 - 9)
    }
}
