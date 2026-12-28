package io.github.danix29.irontier.presentation.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.coach.Breathing
import io.github.danix29.irontier.domain.coach.Readiness
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.domain.gym.TimeVerdict
import io.github.danix29.irontier.domain.gym.Zone
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.recovery.RecoveryStatus
import io.github.danix29.irontier.domain.routine.DayFocus
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.profile.BodyFatInput
import kotlin.math.roundToInt

@get:StringRes
val MuscleGroup.label: Int
    get() = when (this) {
        MuscleGroup.CHEST -> R.string.muscle_chest
        MuscleGroup.LATS -> R.string.muscle_lats
        MuscleGroup.TRAPS -> R.string.muscle_traps
        MuscleGroup.DELTS_ANTERIOR -> R.string.muscle_delts_anterior
        MuscleGroup.DELTS_LATERAL -> R.string.muscle_delts_lateral
        MuscleGroup.DELTS_POSTERIOR -> R.string.muscle_delts_posterior
        MuscleGroup.BICEPS -> R.string.muscle_biceps
        MuscleGroup.TRICEPS -> R.string.muscle_triceps
        MuscleGroup.FOREARMS -> R.string.muscle_forearms
        MuscleGroup.CORE -> R.string.muscle_core
        MuscleGroup.LOWER_BACK -> R.string.muscle_lower_back
        MuscleGroup.QUADS -> R.string.muscle_quads
        MuscleGroup.HAMSTRINGS -> R.string.muscle_hamstrings
        MuscleGroup.GLUTES -> R.string.muscle_glutes
        MuscleGroup.CALVES -> R.string.muscle_calves
    }

@get:StringRes
val Tier.label: Int
    get() = when (this) {
        Tier.UNRANKED -> R.string.tier_unranked
        Tier.BRONZE -> R.string.tier_bronze
        Tier.SILVER -> R.string.tier_silver
        Tier.GOLD -> R.string.tier_gold
        Tier.PLATINUM -> R.string.tier_platinum
        Tier.DIAMOND -> R.string.tier_diamond
        Tier.RUBY -> R.string.tier_ruby
        Tier.MASTER -> R.string.tier_master
        Tier.LEGEND -> R.string.tier_legend
    }

@get:StringRes
val RecoveryStatus.label: Int
    get() = when (this) {
        RecoveryStatus.FATIGUED -> R.string.recovery_fatigued
        RecoveryStatus.RECOVERING -> R.string.recovery_recovering
        RecoveryStatus.RECOVERED -> R.string.recovery_recovered
    }

@get:StringRes
val DayFocus.label: Int
    get() = when (this) {
        DayFocus.FULL_BODY -> R.string.focus_full_body
        DayFocus.UPPER -> R.string.focus_upper
        DayFocus.LOWER -> R.string.focus_lower
        DayFocus.PUSH -> R.string.focus_push
        DayFocus.PULL -> R.string.focus_pull
    }

@get:StringRes
val Equipment.label: Int
    get() = when (this) {
        Equipment.BARBELL -> R.string.equipment_barbell
        Equipment.DUMBBELL -> R.string.equipment_dumbbell
        Equipment.MACHINE -> R.string.equipment_machine
        Equipment.CABLE -> R.string.equipment_cable
        Equipment.BODYWEIGHT -> R.string.equipment_bodyweight
    }

@get:StringRes
val BiologicalSex.label: Int
    get() = when (this) {
        BiologicalSex.MALE -> R.string.sex_male
        BiologicalSex.FEMALE -> R.string.sex_female
    }

@get:StringRes
val ExperienceLevel.label: Int
    get() = when (this) {
        ExperienceLevel.BEGINNER -> R.string.experience_beginner
        ExperienceLevel.INTERMEDIATE -> R.string.experience_intermediate
        ExperienceLevel.ADVANCED -> R.string.experience_advanced
    }

@get:StringRes
val TrainingGoal.label: Int
    get() = when (this) {
        TrainingGoal.HYPERTROPHY -> R.string.goal_hypertrophy
        TrainingGoal.STRENGTH -> R.string.goal_strength
        TrainingGoal.RECOMPOSITION -> R.string.goal_recomposition
    }

@get:StringRes
val ActivityLevel.label: Int
    get() = when (this) {
        ActivityLevel.SEDENTARY -> R.string.activity_sedentary
        ActivityLevel.LIGHT -> R.string.activity_light
        ActivityLevel.MODERATE -> R.string.activity_moderate
        ActivityLevel.HIGH -> R.string.activity_high
        ActivityLevel.VERY_HIGH -> R.string.activity_very_high
    }

@get:StringRes
val Mechanic.label: Int
    get() = when (this) {
        Mechanic.COMPOUND -> R.string.mechanic_compound
        Mechanic.ISOLATION -> R.string.mechanic_isolation
    }

@get:StringRes
val LoadType.label: Int
    get() = when (this) {
        LoadType.EXTERNAL -> R.string.load_external
        LoadType.BODYWEIGHT -> R.string.load_bodyweight
        LoadType.DURATION -> R.string.load_duration
    }

/** "6-10 reps" or "30-60 s". */
@Composable
fun amountText(range: IntRange, loadType: LoadType): String = stringResource(
    if (loadType == LoadType.DURATION) R.string.amount_seconds else R.string.amount_reps,
    formatRange(range),
)

/** "80 kg x 8", "+10 kg x 5", "8 reps" or "45 s". */
@Composable
fun setText(set: PerformedSet): String = setText(set.weightKg, set.reps, set.durationSeconds)

@Composable
fun setText(weightKg: Double, reps: Int, seconds: Int): String {
    val amount = if (seconds > 0) stringResource(R.string.amount_seconds, seconds.toString()) else reps.toString()
    return when {
        weightKg > 0 -> stringResource(R.string.set_loaded, formatDecimal(weightKg), amount)
        seconds > 0 -> amount
        else -> stringResource(R.string.amount_reps, amount)
    }
}

/** Relative strength as a whole number: 100 is the MASTER standard. */
fun points(score: Double): Int = (score * 100).roundToInt()

@get:StringRes
val SocialError.label: Int
    get() = when (this) {
        SocialError.OFFLINE -> R.string.error_offline
        SocialError.UNAVAILABLE -> R.string.error_unavailable
        SocialError.TOO_MANY_REQUESTS -> R.string.error_too_many_requests
        SocialError.OWN_CODE -> R.string.error_own_code
        SocialError.UNKNOWN_CODE -> R.string.error_unknown_code
        SocialError.TOO_MANY_FRIENDS -> R.string.error_too_many_friends
        SocialError.REQUESTS_FULL -> R.string.error_requests_full
        SocialError.INVISIBLE -> R.string.error_invisible
        SocialError.NOT_FOUND -> R.string.error_not_found
        SocialError.ROOM_FULL -> R.string.error_room_full
        SocialError.IDENTITY_LOST -> R.string.error_identity_lost
        SocialError.REJECTED -> R.string.error_rejected
    }

@get:StringRes
val Readiness.label: Int
    get() = when (this) {
        Readiness.LOW -> R.string.readiness_low
        Readiness.NORMAL -> R.string.readiness_normal
        Readiness.HIGH -> R.string.readiness_high
    }

@get:StringRes
val TimeVerdict.label: Int
    get() = when (this) {
        TimeVerdict.OPTIMAL -> R.string.verdict_optimal
        TimeVerdict.MODERATE -> R.string.verdict_moderate
        TimeVerdict.SATURATED -> R.string.verdict_saturated
    }

@get:StringRes
val OccupancyLevel.label: Int
    get() = when (this) {
        OccupancyLevel.EMPTY -> R.string.occupancy_empty
        OccupancyLevel.NORMAL -> R.string.occupancy_normal
        OccupancyLevel.FULL -> R.string.occupancy_full
    }

@get:StringRes
val Zone.label: Int
    get() = when (this) {
        Zone.FREE_WEIGHTS -> R.string.zone_free_weights
        Zone.MACHINES -> R.string.zone_machines
        Zone.CABLES -> R.string.zone_cables
        Zone.FLOOR -> R.string.zone_floor
    }

@get:StringRes
val Breathing.label: Int
    get() = when (this) {
        Breathing.VALSALVA -> R.string.breathing_valsalva
        Breathing.EXHALE_ON_EFFORT -> R.string.breathing_exhale
        Breathing.STEADY -> R.string.breathing_steady
    }

@get:StringRes
val Joint.label: Int
    get() = when (this) {
        Joint.SHOULDER -> R.string.joint_shoulder
        Joint.ELBOW -> R.string.joint_elbow
        Joint.WRIST -> R.string.joint_wrist
        Joint.LOWER_BACK -> R.string.joint_lower_back
        Joint.HIP -> R.string.joint_hip
        Joint.KNEE -> R.string.joint_knee
    }

@get:StringRes
val MealSlot.label: Int
    get() = when (this) {
        MealSlot.BREAKFAST -> R.string.meal_breakfast
        MealSlot.LUNCH -> R.string.meal_lunch
        MealSlot.SNACK -> R.string.meal_snack
        MealSlot.POST_WORKOUT -> R.string.meal_post_workout
        MealSlot.DINNER -> R.string.meal_dinner
    }

@get:StringRes
val BodyFatInput.label: Int
    get() = when (this) {
        BodyFatInput.UNKNOWN -> R.string.body_fat_unknown
        BodyFatInput.KNOWN -> R.string.body_fat_known
        BodyFatInput.TAPE -> R.string.body_fat_tape
    }
