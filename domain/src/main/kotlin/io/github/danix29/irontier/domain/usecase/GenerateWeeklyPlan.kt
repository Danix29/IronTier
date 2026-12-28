package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.routine.RoutineRequest
import io.github.danix29.irontier.domain.routine.WeeklyPlan
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import kotlinx.coroutines.flow.first

/** Returns null when there is no profile yet. */
class GenerateWeeklyPlan(
    private val profiles: ProfileRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val mobility: MobilityRepository,
    private val baselines: BaselineRepository,
    private val tierCalculator: TierCalculator,
    private val generator: RoutineGenerator,
    private val clock: Clock,
) {
    suspend operator fun invoke(availableEquipment: Set<Equipment> = Equipment.entries.toSet()): WeeklyPlan? {
        val profile = profiles.profile.first() ?: return null
        val now = clock.instant()
        val catalog = exercises.exercises.first()
        val history = workouts.setsSince(now - TierCalculator.STRENGTH_WINDOW).first()
        val request = RoutineRequest(
            profile = profile,
            exercises = catalog,
            history = history,
            now = now,
            drills = mobility.drills.first(),
            tiers = tierCalculator.evaluate(profile, history, catalog.associateBy { it.id }, now, baselines.marks.first()),
            availableEquipment = availableEquipment,
        )
        return generator.generate(request)
    }
}
