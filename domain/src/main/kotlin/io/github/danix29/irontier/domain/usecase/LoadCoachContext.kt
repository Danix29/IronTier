package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.coach.CoachContext
import io.github.danix29.irontier.domain.coach.TodayState
import io.github.danix29.irontier.domain.gym.CrowdModel
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.repository.BaselineRepository
import io.github.danix29.irontier.domain.repository.CoachRepository
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.repository.GymProfileRepository
import io.github.danix29.irontier.domain.repository.MobilityRepository
import io.github.danix29.irontier.domain.repository.ProfileRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Gathers once everything the coach looks at. Returns null when there is no profile yet. */
class LoadCoachContext(
    private val profiles: ProfileRepository,
    private val exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    private val mobility: MobilityRepository,
    private val baselines: BaselineRepository,
    private val coach: CoachRepository,
    private val gyms: GymProfileRepository,
    private val settings: SettingsRepository,
    private val recoveryCalculator: RecoveryCalculator,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend operator fun invoke(today: TodayState = TodayState(), occurrence: Int = 0): CoachContext? {
        val profile = profiles.profile.first() ?: return null
        val now = clock.instant()
        val local = now.atZone(zone)
        val catalog = exercises.exercises.first().associateBy { it.id }
        val history = workouts.setsSince(now - TierCalculator.STRENGTH_WINDOW).first()
        val gym = gyms.activeGym.first()
        val reports = gyms.occupancyReports.first()
        val shared = gyms.sharedOccupancy.first()
        return CoachContext(
            profile = profile,
            age = profile.ageOn(local.toLocalDate()),
            now = now,
            hour = local.hour,
            history = history,
            catalog = catalog,
            recovery = recoveryCalculator.evaluate(history, catalog, now),
            marks = baselines.marks.first(),
            gym = gym,
            occupancy = CrowdModel(gym, reports, now, shared).occupancy(local.dayOfWeek, local.hour),
            settings = coach.coachSettings.first(),
            today = today,
            occurrence = occurrence,
            equipment = settings.settings.first().equipment,
            drills = mobility.drills.first(),
            trainingDates = workouts.finishedStarts.first(),
            dayOfWeek = local.dayOfWeek,
            reports = reports,
            sharedOccupancy = shared,
        )
    }
}
