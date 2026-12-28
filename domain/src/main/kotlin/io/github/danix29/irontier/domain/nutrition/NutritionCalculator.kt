package io.github.danix29.irontier.domain.nutrition

import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import java.time.LocalDate
import kotlin.math.pow
import kotlin.math.roundToInt

data class GramRange(val min: Int, val max: Int)

enum class SafetyAdjustment { NO_DEFICIT_UNDER_18, NO_DEFICIT_UNDERWEIGHT, DEFICIT_LIMITED }

enum class BmrFormula { MIFFLIN_ST_JEOR, KATCH_MCARDLE }

/** @property safetyAdjustment why the calorie deficit of the goal was withheld or reduced, if it was. */
data class NutritionPlan(
    val bmrKcal: Int,
    val tdeeKcal: Int,
    val targetKcal: Int,
    val protein: GramRange,
    val fat: GramRange,
    val carbs: GramRange,
    val safetyAdjustment: SafetyAdjustment?,
    val formula: BmrFormula = BmrFormula.MIFFLIN_ST_JEOR,
)

/** General guidance for healthy people, not medical advice. */
class NutritionCalculator {
    fun calculate(profile: UserProfile, today: LocalDate): NutritionPlan {
        val age = profile.ageOn(today)
        require(age in UserProfile.AGE_RANGE) { "age must be in ${UserProfile.AGE_RANGE}, was $age" }

        val bmr = basalMetabolicRate(profile, age)
        val tdee = bmr * profile.activity.factor
        val (target, adjustment) = energyTarget(profile, age, tdee)

        val macroWeight = macroReferenceWeightKg(profile)
        val proteinPerKg = proteinGramsPerKg(profile.goal)
        val proteinMin = proteinPerKg.start * macroWeight
        val proteinMax = proteinPerKg.endInclusive * macroWeight
        val fatMin = maxOf(MIN_FAT_GRAMS_PER_KG * macroWeight, target * MIN_FAT_ENERGY / KCAL_PER_GRAM_FAT)
        val fatMax = maxOf(fatMin, target * MAX_FAT_ENERGY / KCAL_PER_GRAM_FAT)

        return NutritionPlan(
            bmrKcal = bmr.roundToInt(),
            tdeeKcal = tdee.roundToInt(),
            targetKcal = target.roundToInt(),
            protein = GramRange(proteinMin.roundToInt(), proteinMax.roundToInt()),
            fat = GramRange(fatMin.roundToInt(), fatMax.roundToInt()),
            carbs = GramRange(
                min = remainingCarbs(target, proteinMax, fatMax),
                max = remainingCarbs(target, proteinMin, fatMin),
            ),
            safetyAdjustment = adjustment,
            formula = formulaFor(profile),
        )
    }

    private fun formulaFor(profile: UserProfile): BmrFormula =
        if (BodyComposition.of(profile)?.isReliable == true) BmrFormula.KATCH_MCARDLE else BmrFormula.MIFFLIN_ST_JEOR

    private fun basalMetabolicRate(profile: UserProfile, age: Int): Double {
        BodyComposition.of(profile)?.takeIf { it.isReliable }?.let { return 370 + 21.6 * it.leanMassKg }
        val sexOffset = when (profile.sex) {
            BiologicalSex.MALE -> 5
            BiologicalSex.FEMALE -> -161
        }
        return 10 * profile.weightKg + 6.25 * profile.heightCm - 5 * age + sexOffset
    }

    private fun energyTarget(profile: UserProfile, age: Int, tdee: Double): Pair<Double, SafetyAdjustment?> {
        val goalTarget = tdee * energyFactor(profile.goal)
        val lowestDeficitTarget = minOf(tdee, minimumDeficitKcal(profile.sex))
        return when {
            goalTarget >= tdee -> goalTarget to null
            age < ADULT_AGE -> tdee to SafetyAdjustment.NO_DEFICIT_UNDER_18
            profile.weightKg < weightAtBmi(UNDERWEIGHT_BMI, profile) -> tdee to SafetyAdjustment.NO_DEFICIT_UNDERWEIGHT
            goalTarget < lowestDeficitTarget -> lowestDeficitTarget to SafetyAdjustment.DEFICIT_LIMITED
            else -> goalTarget to null
        }
    }

    /** Customary floors below which diets call for medical supervision. */
    private fun minimumDeficitKcal(sex: BiologicalSex): Double = when (sex) {
        BiologicalSex.MALE -> 1500.0
        BiologicalSex.FEMALE -> 1200.0
    }

    private fun energyFactor(goal: TrainingGoal): Double = when (goal) {
        TrainingGoal.HYPERTROPHY -> 1.10
        TrainingGoal.STRENGTH -> 1.05
        TrainingGoal.RECOMPOSITION -> 0.90
    }

    private fun proteinGramsPerKg(goal: TrainingGoal): ClosedFloatingPointRange<Double> = when (goal) {
        TrainingGoal.HYPERTROPHY, TrainingGoal.STRENGTH -> 1.6..2.2
        TrainingGoal.RECOMPOSITION -> 1.8..2.4
    }

    /** Lean mass decides when it is known. Otherwise, above BMI 30 only a quarter of the excess counts: adipose tissue barely raises protein needs. */
    private fun macroReferenceWeightKg(profile: UserProfile): Double {
        BodyComposition.referenceWeightKg(profile)?.let { return it }
        val obesityThreshold = weightAtBmi(OBESITY_BMI, profile)
        val excess = (profile.weightKg - obesityThreshold).coerceAtLeast(0.0)
        return profile.weightKg - excess * (1 - COUNTED_EXCESS)
    }

    private fun weightAtBmi(bmi: Double, profile: UserProfile): Double = bmi * (profile.heightCm / 100).pow(2)

    private fun remainingCarbs(target: Double, protein: Double, fat: Double): Int =
        ((target - protein * KCAL_PER_GRAM_PROTEIN - fat * KCAL_PER_GRAM_FAT) / KCAL_PER_GRAM_CARBS)
            .roundToInt()
            .coerceAtLeast(0)

    private companion object {
        const val KCAL_PER_GRAM_PROTEIN = 4
        const val KCAL_PER_GRAM_CARBS = 4
        const val KCAL_PER_GRAM_FAT = 9
        const val MIN_FAT_GRAMS_PER_KG = 0.8
        const val MIN_FAT_ENERGY = 0.20
        const val MAX_FAT_ENERGY = 0.35
        const val ADULT_AGE = 18
        const val UNDERWEIGHT_BMI = 18.5
        const val OBESITY_BMI = 30.0
        const val COUNTED_EXCESS = 0.25
    }
}
