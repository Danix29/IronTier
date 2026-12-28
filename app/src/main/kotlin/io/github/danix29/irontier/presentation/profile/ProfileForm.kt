package io.github.danix29.irontier.presentation.profile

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

    /** Null while something is missing or out of range. */
    fun toProfile(today: LocalDate): UserProfile? {
        if (sex == null || !isBirthDateValid(today) || !isWeightValid || !isHeightValid) return null
        return UserProfile(
            sex = sex,
            birthDate = birthDate!!,
            weightKg = weight.toDecimalOrNull()!!,
            heightCm = height.toDecimalOrNull()!!,
            experience = experience,
            goal = goal,
            activity = activity,
            trainingDaysPerWeek = trainingDays,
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
        )
    }
}
