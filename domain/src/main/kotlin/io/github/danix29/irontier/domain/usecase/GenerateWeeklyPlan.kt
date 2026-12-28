package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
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
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Returns null when there is no profile yet. One instance shared by the screens makes each week only once. */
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
    private val making = Mutex()
    private var latest: Pair<Source, WeeklyPlan>? = null

    suspend operator fun invoke(availableEquipment: Set<Equipment> = Equipment.entries.toSet()): WeeklyPlan? {
        val profile = profiles.profile.first() ?: return null
        val now = clock.instant()
        val source = Source(
            profile = profile,
            exercises = exercises.exercises.first(),
            history = workouts.setsSince(now - TierCalculator.STRENGTH_WINDOW).first(),
            drills = mobility.drills.first(),
            marks = baselines.marks.first(),
            equipment = availableEquipment,
            moment = now.epochSecond / LIFETIME_SECONDS,
        )
        return making.withLock {
            latest?.takeIf { it.first == source }?.second ?: generate(source, now).also { latest = source to it }
        }
    }

    private fun generate(source: Source, now: Instant): WeeklyPlan = generator.generate(
        RoutineRequest(
            profile = source.profile,
            exercises = source.exercises,
            history = source.history,
            now = now,
            drills = source.drills,
            tiers = tierCalculator.evaluate(source.profile, source.history, source.exercises.associateBy { it.id }, now, source.marks),
            availableEquipment = source.equipment,
        ),
    )

    /** Everything a week depends on. @property moment fatigue fades, so no week is good for long. */
    private data class Source(
        val profile: UserProfile,
        val exercises: List<Exercise>,
        val history: List<PerformedSet>,
        val drills: List<MobilityDrill>,
        val marks: List<BaselineMark>,
        val equipment: Set<Equipment>,
        val moment: Long,
    )

    private companion object {
        const val LIFETIME_SECONDS = 15 * 60
    }
}
