package io.github.danix29.irontier.domain

import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.MainLift
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

val NOW: Instant = Instant.parse("2026-12-28T12:00:00Z")
val TODAY: LocalDate = LocalDate.parse("2026-12-28")

fun hoursAgo(hours: Number): Instant = NOW.minus(Duration.ofMinutes((hours.toDouble() * 60).toLong()))

fun daysAgo(days: Number): Instant = hoursAgo(days.toDouble() * 24)

fun profile(
    sex: BiologicalSex = BiologicalSex.MALE,
    ageYears: Int = 25,
    weightKg: Double = 80.0,
    heightCm: Double = 180.0,
    experience: ExperienceLevel = ExperienceLevel.INTERMEDIATE,
    goal: TrainingGoal = TrainingGoal.HYPERTROPHY,
    activity: ActivityLevel = ActivityLevel.MODERATE,
    trainingDaysPerWeek: Int = 4,
) = UserProfile(sex, TODAY.minusYears(ageYears.toLong()), weightKg, heightCm, experience, goal, activity, trainingDaysPerWeek)

val BENCH = Exercise(
    id = "bench",
    name = "Press de banca",
    mechanic = Mechanic.COMPOUND,
    equipment = Equipment.BARBELL,
    loadType = LoadType.EXTERNAL,
    stimulus = mapOf(MuscleGroup.CHEST to 1.0, MuscleGroup.TRICEPS to 0.5),
    standard = StrengthStandard.RelativeLoad(MainLift.BENCH_PRESS),
)

val PULL_UP = Exercise(
    id = "pull_up",
    name = "Dominada",
    mechanic = Mechanic.COMPOUND,
    equipment = Equipment.BODYWEIGHT,
    loadType = LoadType.BODYWEIGHT,
    stimulus = mapOf(MuscleGroup.LATS to 1.0, MuscleGroup.BICEPS to 0.5),
    bodyweightFraction = 1.0,
    standard = StrengthStandard.RelativeLoad(MainLift.BENCH_PRESS, proportion = 0.9),
)

val PLANK = Exercise(
    id = "plank",
    name = "Plancha",
    mechanic = Mechanic.ISOLATION,
    equipment = Equipment.BODYWEIGHT,
    loadType = LoadType.DURATION,
    stimulus = mapOf(MuscleGroup.CORE to 1.0),
    standard = StrengthStandard.HoldTime(masterSeconds = 300),
)

val CALF_RAISE = Exercise(
    id = "calf_raise",
    name = "Elevación de talón a una pierna",
    mechanic = Mechanic.ISOLATION,
    equipment = Equipment.BODYWEIGHT,
    loadType = LoadType.BODYWEIGHT,
    stimulus = mapOf(MuscleGroup.CALVES to 1.0),
    bodyweightFraction = 1.0,
    standard = StrengthStandard.Repetitions(masterMale = 48, masterFemale = 42),
)

val CUSTOM_CURL = Exercise(
    id = "custom_curl",
    name = "Curl propio",
    mechanic = Mechanic.ISOLATION,
    equipment = Equipment.DUMBBELL,
    loadType = LoadType.EXTERNAL,
    stimulus = mapOf(MuscleGroup.BICEPS to 1.0),
    isCustom = true,
)

val EXERCISES: Map<String, Exercise> =
    listOf(BENCH, PULL_UP, PLANK, CALF_RAISE, CUSTOM_CURL).associateBy { it.id }

fun set(
    exercise: Exercise = BENCH,
    weightKg: Double = 0.0,
    reps: Int = 0,
    seconds: Int = 0,
    rir: Int = 0,
    at: Instant = NOW,
    sessionId: Long = at.epochSecond,
    bodyWeightKg: Double = 80.0,
) = PerformedSet(sessionId, exercise.id, at, bodyWeightKg, rir, weightKg, reps, seconds)
