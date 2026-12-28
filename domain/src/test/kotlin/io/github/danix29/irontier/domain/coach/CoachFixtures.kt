package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.recovery.RecoveryStatus
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.Duration
import java.time.Instant

val CATALOG: Map<String, Exercise> = ExerciseCatalog.exercises.associateBy { it.id }

fun context(
    profile: UserProfile = profile(),
    age: Int = 25,
    history: List<PerformedSet> = emptyList(),
    marks: List<BaselineMark> = emptyList(),
    settings: CoachSettings = CoachSettings(),
    today: TodayState = TodayState(),
    gym: GymProfile = GymCatalog.BASIC_FIT_HILADOS,
    hour: Int = 18,
    occupancy: Int? = null,
    recovery: Map<MuscleGroup, MuscleRecovery> = emptyMap(),
    occurrence: Int = 0,
    now: Instant = NOW,
) = CoachContext(
    profile = profile,
    age = age,
    now = now,
    hour = hour,
    history = history,
    catalog = CATALOG,
    recovery = recovery,
    marks = marks,
    gym = gym,
    occupancy = occupancy,
    settings = settings,
    today = today,
    occurrence = occurrence,
)

fun item(
    id: String,
    sets: Int = 3,
    target: SetTarget = SetPrescription.targetFor(CATALOG.getValue(id), profile()),
    loadKg: Double? = null,
) = CoachItem(CATALOG.getValue(id), sets, target, loadKg = loadKg)

fun items(vararg ids: String) = ids.map { item(it) }

fun List<CoachItem>.ids() = map { it.exercise.id }

fun fatigued(muscle: MuscleGroup, fatigue: Double) =
    mapOf(muscle to MuscleRecovery(fatigue, RecoveryStatus.FATIGUED, NOW, 24.0))

/** One session of equal sets, [daysAgo] days ago. */
fun session(
    id: String,
    daysAgo: Number,
    weightKg: Double = 0.0,
    reps: Int = 8,
    sets: Int = 3,
    rir: Int = 2,
    seconds: Int = 0,
): List<PerformedSet> {
    val at = NOW.minus(Duration.ofMinutes((daysAgo.toDouble() * 24 * 60).toLong()))
    return List(sets) {
        PerformedSet(at.epochSecond, id, at.plusSeconds(it * 180L), 80.0, rir, weightKg, if (seconds > 0) 0 else reps, seconds)
    }
}

/** Trains [id] every [every] days during [weeks] weeks, ending [lastDaysAgo] days ago. */
fun block(id: String, weeks: Int, lastDaysAgo: Int = 1, every: Int = 3, weightKg: Double = 60.0): List<PerformedSet> =
    (lastDaysAgo until weeks * 7 step every).flatMap { session(id, it, weightKg) }
