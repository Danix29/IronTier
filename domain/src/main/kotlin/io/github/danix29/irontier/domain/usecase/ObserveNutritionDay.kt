package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.DailyIntake
import io.github.danix29.irontier.domain.nutrition.HydrationGoal
import io.github.danix29.irontier.domain.nutrition.HydrationPlanner
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.nutrition.NutritionPlan
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.TrainingLoad
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class NutritionDay(
    val date: LocalDate,
    val plan: NutritionPlan,
    val intake: DailyIntake,
    val remaining: Nutrients,
    val water: HydrationGoal,
    val drunkMl: Int,
)

/** Emits null while there is no profile or the age is out of range. */
class ObserveNutritionDay(
    private val profiles: ProfileRepository,
    private val workouts: WorkoutRepository,
    private val diary: DiaryRepository,
    private val calculator: NutritionCalculator,
    private val zone: ZoneId,
) {
    operator fun invoke(date: LocalDate): Flow<NutritionDay?> {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        return combine(
            profiles.profile,
            workouts.setsSince(start),
            diary.entriesOn(date),
            diary.waterOn(date),
            diary.waterAdjustmentMl,
        ) { profile, sets, entries, drunkMl, adjustmentMl ->
            if (profile == null || profile.ageOn(date) !in UserProfile.AGE_RANGE) return@combine null
            val plan = calculator.calculate(profile, date)
            val intake = DailyIntake(entries)
            val load = TrainingLoad.of(sets.filter { it.completedAt < end })
            val water = HydrationPlanner.goal(profile.weightKg, profile.ageOn(date), load, adjustmentMl)
            NutritionDay(date, plan, intake, intake.remaining(plan), water, drunkMl)
        }
    }
}
