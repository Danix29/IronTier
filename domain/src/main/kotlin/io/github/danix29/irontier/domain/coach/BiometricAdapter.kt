package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.ResistanceProfile
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.routine.SetTarget
import kotlin.math.roundToInt

/** Rest, tempo, breathing and volume for this body. Rules R091-R100. */
object BiometricAdapter {
    private val REST_BY_DEMAND = listOf(60, 90, 120, 150, 180)
    private val REST_RANGE = 60..240
    private const val HEAVY_EFFORT = 7
    private const val HEAVY_DEMAND = 4
    private const val FEMALE_REST = 0.85
    private const val OLDER_AGE = 45
    private const val OLDER_REST = 1.2
    private const val LONG_COMPOUND_SETS = 4
    private const val MIN_SETS = 2
    private const val TALL_CM = 188.0
    private const val TALL_REP = 1.1
    private const val ADULT_AGE = 18
    private const val YOUTH_REPS = 6
    private const val YOUTH_REPS_WIDTH = 2
    private const val YOUTH_RIR = 2

    /** R091, R092 and R093. */
    fun restSeconds(item: CoachItem, context: CoachContext): Int {
        val isCompound = item.exercise.mechanic == Mechanic.COMPOUND
        val goal = when {
            context.profile.goal == TrainingGoal.STRENGTH && isCompound -> 30
            context.profile.goal == TrainingGoal.RECOMPOSITION -> -15
            else -> 0
        }
        val intensity = if (isHeavy(item.exercise, item.target)) 30 else 0
        var seconds = (REST_BY_DEMAND[item.traits.neuralDemand - 1] + goal + intensity).toDouble()
        if (context.profile.sex == BiologicalSex.FEMALE) seconds *= FEMALE_REST
        if (context.age >= OLDER_AGE) seconds *= OLDER_REST
        return ((seconds / 5).roundToInt() * 5).coerceIn(REST_RANGE)
    }

    /** R093 and R095. */
    fun adaptVolume(item: CoachItem, context: CoachContext): CoachItem {
        val isCompound = item.exercise.mechanic == Mechanic.COMPOUND
        return when {
            isCompound && context.age >= OLDER_AGE && item.sets >= LONG_COMPOUND_SETS -> item.withSets(item.sets - 1)
            !isCompound && context.profile.goal == TrainingGoal.RECOMPOSITION && item.sets > MIN_SETS -> item.withSets(item.sets - 1)
            else -> item
        }
    }

    /** R094: a longer range of motion takes longer. */
    fun repetitionLength(context: CoachContext): Double = if (context.profile.heightCm > TALL_CM) TALL_REP else 1.0

    /** R096 is applied by the ladder with this value. 0 when unknown. */
    fun bodyFat(context: CoachContext): Double = BodyComposition.of(context.profile)?.bodyFatPercent ?: 0.0

    /** R098. Null for timed exercises. */
    fun tempo(item: CoachItem, context: CoachContext): Tempo? {
        if (item.exercise.loadType == LoadType.DURATION) return null
        val isCompound = item.exercise.mechanic == Mechanic.COMPOUND
        return when (item.traits.profile) {
            ResistanceProfile.LENGTHENED ->
                if (isCompound && context.profile.goal == TrainingGoal.STRENGTH) Tempo(2, 1, 1, 0) else Tempo(3, 1, 1, 0)
            ResistanceProfile.MIDDLE -> Tempo(3, 0, 1, 0)
            ResistanceProfile.SHORTENED -> Tempo(2, 0, 1, 1)
        }
    }

    /** R099. */
    fun breathing(item: CoachItem, context: CoachContext): Breathing = breathing(item.exercise, item.target, context.age)

    fun breathing(exercise: Exercise, target: SetTarget, age: Int): Breathing = when {
        exercise.loadType == LoadType.DURATION -> Breathing.STEADY
        isHeavy(exercise, target) && exercise.loadType == LoadType.EXTERNAL && ExerciseTraits.of(exercise).neuralDemand >= HEAVY_DEMAND &&
            !JointGuard.avoidsBreathHolding(age) -> Breathing.VALSALVA
        else -> Breathing.EXHALE_ON_EFFORT
    }

    /** Seven repetitions to failure are about 80 % of the maximum. */
    private fun isHeavy(exercise: Exercise, target: SetTarget): Boolean =
        exercise.loadType != LoadType.DURATION && target.range.first + target.rir <= HEAVY_EFFORT

    /** R100. */
    fun protectYouth(item: CoachItem, context: CoachContext): CoachItem {
        if (context.age >= ADULT_AGE) return item
        val range = item.target.range
        val safe = if (range.first >= YOUTH_REPS) range else YOUTH_REPS..maxOf(range.last, YOUTH_REPS + YOUTH_REPS_WIDTH)
        return item.copy(target = item.target.copy(range = safe)).withRir(maxOf(item.target.rir, YOUTH_RIR))
    }
}
