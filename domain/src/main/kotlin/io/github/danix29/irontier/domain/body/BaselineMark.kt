package io.github.danix29.irontier.domain.body

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.StrengthStandard
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.tier.BaselineStrength
import io.github.danix29.irontier.domain.tier.OneRepMax
import io.github.danix29.irontier.domain.tier.StrengthIndex
import io.github.danix29.irontier.domain.tier.TierCalculator
import java.time.Instant

enum class VariantLoad { NONE, ADDED, ASSISTANCE }

/**
 * Ways of doing a calisthenics exercise, each compared with the reference exercise of the catalog.
 *
 * @property label user-facing name, in Spanish like the rest of the catalog data.
 * @property bodyweightFactor share of the body weight that is lifted. The push-up on the floor (0.64), on the knees
 *   (0.49), with the hands (0.55) or the feet (0.70) raised 30 cm come from Ebben et al. (2011), "Kinetic analysis of
 *   several variations of push-ups". Every other factor is an OWN ESTIMATE of its difficulty, not a measured load.
 */
enum class CalisthenicsVariant(
    val exerciseId: String,
    val label: String,
    val bodyweightFactor: Double,
    val load: VariantLoad = VariantLoad.NONE,
) {
    PUSH_UP_FULL("push_up", "Completas estrictas", 0.64),
    PUSH_UP_KNEES("push_up", "Con rodillas", 0.49),
    PUSH_UP_INCLINE("push_up", "Inclinadas", 0.55),
    PUSH_UP_DECLINE("push_up", "Declinadas", 0.70),
    PUSH_UP_DIAMOND("push_up", "Diamante", 0.68),
    PUSH_UP_ARCHER("push_up", "Arquero", 0.90),
    PUSH_UP_WEIGHTED("push_up", "Lastradas", 0.64, VariantLoad.ADDED),
    PULL_UP_STRICT("pull_up", "Estrictas", 1.0),
    PULL_UP_ASSISTED("pull_up", "Asistidas", 1.0, VariantLoad.ASSISTANCE),
    PULL_UP_WEIGHTED("pull_up", "Lastradas", 1.0, VariantLoad.ADDED),
    DIP_STRICT("dip", "Estrictos", 1.0),
    DIP_ASSISTED("dip", "Asistidos", 1.0, VariantLoad.ASSISTANCE),
    DIP_WEIGHTED("dip", "Lastrados", 1.0, VariantLoad.ADDED),
    SPLIT_SQUAT("split_squat", "Zancada estática", 0.80, VariantLoad.ADDED),
    BULGARIAN_SQUAT("split_squat", "Búlgara", 1.0, VariantLoad.ADDED),
    PISTOL_SQUAT("split_squat", "Pistol", 1.45, VariantLoad.ADDED),
    ;

    companion object {
        fun of(exerciseId: String): List<CalisthenicsVariant> = entries.filter { it.exerciseId == exerciseId }
    }
}

/**
 * A best performance the user already had before using the app. It ranks muscles and suggests loads, but it is not
 * training: it adds no fatigue, volume or records.
 *
 * @property weightKg external load or, in an assisted variant, the assistance.
 */
data class BaselineMark(
    val exerciseId: String,
    val recordedAt: Instant,
    val weightKg: Double = 0.0,
    val reps: Int = 0,
    val durationSeconds: Int = 0,
    val variant: CalisthenicsVariant? = null,
) {
    init {
        require(exerciseId.isNotBlank()) { "exerciseId must not be blank" }
        require(weightKg in 0.0..PerformedSet.MAX_WEIGHT_KG) { "weightKg out of range: $weightKg" }
        require(reps >= 0 && durationSeconds >= 0) { "reps and durationSeconds must not be negative" }
        require(reps > 0 || durationSeconds > 0) { "a mark needs repetitions or a duration" }
        require(variant == null || variant.exerciseId == exerciseId) { "$variant is not a variant of $exerciseId" }
    }
}

object BaselineEvaluator {
    /** Everything that was lifted, body weight included. */
    fun totalLoadKg(mark: BaselineMark, exercise: Exercise, bodyWeightKg: Double): Double {
        val body = (mark.variant?.bodyweightFactor ?: exercise.bodyweightFraction) * bodyWeightKg
        val external = if (mark.variant?.load == VariantLoad.ASSISTANCE) -mark.weightKg else mark.weightKg
        return (body + external).coerceAtLeast(0.0)
    }

    /** One-repetition maximum, body weight included. Null for timed marks. */
    fun oneRepMaxKg(mark: BaselineMark, exercise: Exercise, bodyWeightKg: Double): Double? =
        if (mark.reps == 0) null else OneRepMax.epley(totalLoadKg(mark, exercise, bodyWeightKg), mark.reps)

    /** Fraction of the MASTER standard, or null when the exercise has none or the mark is in another unit. */
    fun strengthIndex(mark: BaselineMark, exercise: Exercise, profile: UserProfile): Double? =
        when (val standard = exercise.standard) {
            null -> null
            is StrengthStandard.RelativeLoad -> oneRepMaxKg(mark, exercise, profile.weightKg)?.let {
                StrengthIndex.ofOneRepMax(it, profile.weightKg * BodyComposition.strengthScale(profile), standard, profile.sex)
            }
            is StrengthStandard.Repetitions ->
                referenceReps(mark, exercise, profile.weightKg)?.let { it / standard.master(profile.sex) }
            is StrengthStandard.HoldTime ->
                if (mark.durationSeconds == 0) null else mark.durationSeconds.toDouble() / standard.masterSeconds
        }

    /** Repetitions of the reference exercise that would need the same strength (Epley, solved for repetitions). */
    fun referenceReps(mark: BaselineMark, exercise: Exercise, bodyWeightKg: Double): Double? {
        if (mark.reps == 0) return null
        val reference = exercise.bodyweightFraction * bodyWeightKg
        if (reference == 0.0) return mark.reps.toDouble()
        val maximum = totalLoadKg(mark, exercise, bodyWeightKg) * (1 + mark.reps / EPLEY_REPS)
        return (EPLEY_REPS * (maximum / reference - 1)).coerceAtLeast(0.0)
    }

    fun strengths(
        marks: List<BaselineMark>,
        exercises: Map<String, Exercise>,
        profile: UserProfile,
        now: Instant,
    ): List<BaselineStrength> = marks
        .filter { it.recordedAt >= now - TierCalculator.STRENGTH_WINDOW }
        .mapNotNull { mark ->
            val exercise = exercises[mark.exerciseId] ?: return@mapNotNull null
            strengthIndex(mark, exercise, profile)?.let { BaselineStrength(exercise, it) }
        }

    private const val EPLEY_REPS = 30.0
}
