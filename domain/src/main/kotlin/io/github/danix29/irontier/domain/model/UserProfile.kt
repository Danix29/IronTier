package io.github.danix29.irontier.domain.model

import io.github.danix29.irontier.domain.body.BodyMeasurements
import java.time.LocalDate
import java.time.Period

enum class BiologicalSex { MALE, FEMALE }

enum class ExperienceLevel { BEGINNER, INTERMEDIATE, ADVANCED }

enum class TrainingGoal { HYPERTROPHY, STRENGTH, RECOMPOSITION }

/** Standard physical activity multipliers applied to the basal metabolic rate. */
enum class ActivityLevel(val factor: Double) {
    SEDENTARY(1.2),
    LIGHT(1.375),
    MODERATE(1.55),
    HIGH(1.725),
    VERY_HIGH(1.9),
}

/**
 * @property bodyFatPercent measured by a scale, calipers or a scan. It wins over the estimate from [measurements].
 */
data class UserProfile(
    val sex: BiologicalSex,
    val birthDate: LocalDate,
    val weightKg: Double,
    val heightCm: Double,
    val experience: ExperienceLevel,
    val goal: TrainingGoal,
    val activity: ActivityLevel,
    val trainingDaysPerWeek: Int,
    val bodyFatPercent: Double? = null,
    val measurements: BodyMeasurements? = null,
) {
    init {
        require(weightKg in WEIGHT_RANGE_KG) { "weightKg must be in $WEIGHT_RANGE_KG, was $weightKg" }
        require(heightCm in HEIGHT_RANGE_CM) { "heightCm must be in $HEIGHT_RANGE_CM, was $heightCm" }
        require(trainingDaysPerWeek in TRAINING_DAYS_RANGE) {
            "trainingDaysPerWeek must be in $TRAINING_DAYS_RANGE, was $trainingDaysPerWeek"
        }
        require(bodyFatPercent == null || bodyFatPercent in BODY_FAT_RANGE) {
            "bodyFatPercent must be in $BODY_FAT_RANGE, was $bodyFatPercent"
        }
    }

    fun ageOn(date: LocalDate): Int = Period.between(birthDate, date).years

    companion object {
        /** Checked where age matters, because it depends on the current date. */
        val AGE_RANGE = 14..100
        val WEIGHT_RANGE_KG = 30.0..300.0
        val HEIGHT_RANGE_CM = 120.0..230.0
        val TRAINING_DAYS_RANGE = 2..6
        val BODY_FAT_RANGE = 3.0..60.0
    }
}
