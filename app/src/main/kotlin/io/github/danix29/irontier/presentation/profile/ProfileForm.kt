package io.github.danix29.irontier.presentation.profile

import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.toDecimalOrNull
import java.time.DateTimeException
import java.time.LocalDate
import java.time.Period

/** How the user tells their body fat. */
enum class BodyFatInput { UNKNOWN, KNOWN, TAPE }

/** Text fields keep what the user typed; [toProfile] decides whether it makes sense. */
data class ProfileForm(
    val sex: BiologicalSex? = null,
    val day: String = "",
    val month: String = "",
    val year: String = "",
    val weight: String = "",
    val height: String = "",
    val experience: ExperienceLevel = ExperienceLevel.BEGINNER,
    val goal: TrainingGoal = TrainingGoal.HYPERTROPHY,
    val activity: ActivityLevel = ActivityLevel.MODERATE,
    val trainingDays: Int = 4,
    val bodyFatInput: BodyFatInput = BodyFatInput.UNKNOWN,
    val bodyFat: String = "",
    val neck: String = "",
    val waist: String = "",
    val hip: String = "",
) {
    val birthDate: LocalDate?
        get() = try {
            LocalDate.of(year.toInt(), month.toInt(), day.toInt())
        } catch (_: NumberFormatException) {
            null
        } catch (_: DateTimeException) {
            null
        }

    /** Before this, an invalid date only means that the user has not finished typing. */
    val isBirthDateWritten: Boolean get() = day.isNotEmpty() && month.isNotEmpty() && year.length == 4

    fun isBirthDateValid(today: LocalDate): Boolean =
        birthDate?.let { Period.between(it, today).years in UserProfile.AGE_RANGE && it <= today } ?: false

    val isWeightValid: Boolean get() = weight.toDecimalOrNull()?.let { it in UserProfile.WEIGHT_RANGE_KG } ?: false

    val isHeightValid: Boolean get() = height.toDecimalOrNull()?.let { it in UserProfile.HEIGHT_RANGE_CM } ?: false

    val isBodyFatValid: Boolean get() = bodyFat.toDecimalOrNull()?.let { it in UserProfile.BODY_FAT_RANGE } ?: false

    val isNeckValid: Boolean get() = neck.toDecimalOrNull()?.let { it in BodyMeasurements.NECK_RANGE_CM } ?: false

    val isWaistValid: Boolean get() = waist.toDecimalOrNull()?.let { it in BodyMeasurements.WAIST_RANGE_CM } ?: false

    val isHipValid: Boolean get() = hip.toDecimalOrNull()?.let { it in BodyMeasurements.HIP_RANGE_CM } ?: false

    /** The formula for men lives on the difference between both, so one of them is badly measured. */
    val isWaistTooSmall: Boolean
        get() = sex != BiologicalSex.FEMALE && isNeckValid && isWaistValid && waist.toDecimalOrNull()!! <= neck.toDecimalOrNull()!!

    /** Null while a measurement is missing or wrong. */
    private val measurements: BodyMeasurements?
        get() {
            if (!isNeckValid || !isWaistValid || isWaistTooSmall) return null
            val tape = BodyMeasurements(neck.toDecimalOrNull()!!, waist.toDecimalOrNull()!!)
            if (sex != BiologicalSex.FEMALE) return tape
            return if (isHipValid) tape.copy(hipCm = hip.toDecimalOrNull()) else null
        }

    /** What the data written so far says about the body. */
    fun composition(today: LocalDate): BodyComposition? = toProfile(today)?.let(BodyComposition::of)

    /** Null while something is missing or out of range. */
    fun toProfile(today: LocalDate): UserProfile? {
        if (sex == null || !isBirthDateValid(today) || !isWeightValid || !isHeightValid) return null
        if (bodyFatInput == BodyFatInput.KNOWN && !isBodyFatValid) return null
        if (bodyFatInput == BodyFatInput.TAPE && measurements == null) return null
        return UserProfile(
            sex = sex,
            birthDate = birthDate!!,
            weightKg = weight.toDecimalOrNull()!!,
            heightCm = height.toDecimalOrNull()!!,
            experience = experience,
            goal = goal,
            activity = activity,
            trainingDaysPerWeek = trainingDays,
            bodyFatPercent = if (bodyFatInput == BodyFatInput.KNOWN) bodyFat.toDecimalOrNull() else null,
            measurements = if (bodyFatInput == BodyFatInput.TAPE) measurements else null,
        )
    }

    companion object {
        fun of(profile: UserProfile) = ProfileForm(
            sex = profile.sex,
            day = profile.birthDate.dayOfMonth.toString(),
            month = profile.birthDate.monthValue.toString(),
            year = profile.birthDate.year.toString(),
            weight = formatDecimal(profile.weightKg),
            height = formatDecimal(profile.heightCm),
            experience = profile.experience,
            goal = profile.goal,
            activity = profile.activity,
            trainingDays = profile.trainingDaysPerWeek,
            bodyFatInput = when {
                profile.bodyFatPercent != null -> BodyFatInput.KNOWN
                profile.measurements != null -> BodyFatInput.TAPE
                else -> BodyFatInput.UNKNOWN
            },
            bodyFat = profile.bodyFatPercent?.let(::formatDecimal).orEmpty(),
            neck = profile.measurements?.let { formatDecimal(it.neckCm) }.orEmpty(),
            waist = profile.measurements?.let { formatDecimal(it.waistCm) }.orEmpty(),
            hip = profile.measurements?.hipCm?.let(::formatDecimal).orEmpty(),
        )
    }
}
