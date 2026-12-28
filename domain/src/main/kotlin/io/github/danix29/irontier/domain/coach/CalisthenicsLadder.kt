package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.body.BaselineEvaluator
import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.tier.TierCalculator

/** From the first assisted repetition to the weighted ones. Rules R081-R090. */
object CalisthenicsLadder {
    /**
     * @property factor share of body weight lifted. Null for assisted machines, where the load already is what is lifted.
     * @property fromReps repetitions of the base exercise from which this step makes sense.
     */
    private data class Step(val id: String, val factor: Double?, val fromReps: Double)

    /** Thresholds are own judgement. The key is the base exercise, the one marks and plans refer to. */
    private val LADDERS = mapOf(
        "push_up" to listOf( // R081
            Step("knee_push_up", 0.49, 0.0),
            Step("incline_push_up", 0.55, 5.0),
            Step("push_up", 0.64, 10.0),
            Step("diamond_push_up", 0.68, 23.0),
            Step("decline_push_up", 0.70, 30.0),
            Step("archer_push_up", 0.90, 40.0),
        ),
        "pull_up" to listOf(Step("assisted_pull_up", null, 0.0), Step("pull_up", 1.0, 1.0)), // R082
        "dip" to listOf(Step("assisted_dip", null, 0.0), Step("dip", 1.0, 1.0)), // R083
        "split_squat" to listOf( // R084
            Step("split_squat", 0.80, 0.0),
            Step("bulgarian_split_squat", 1.0, 20.0),
            Step("pistol_squat", 1.45, 33.0),
        ),
    )
    private const val EPLEY_REPS = 30.0
    private const val HIGH_BODY_FAT = 30.0
    private const val REPS_OVER_RANGE = 3
    private const val LOW_MAXIMUM = 8
    private const val QUALITY_SHARE = 0.7
    private const val HARD_MAXIMUM = 5
    private const val LONG_HOLD_SECONDS = 90

    /** R087. */
    fun effectiveLoadKg(exercise: Exercise, bodyWeightKg: Double, extraKg: Double): Double =
        exercise.bodyweightFraction * bodyWeightKg + extraKg

    /** Strict repetitions to failure of the base exercise, from any step of its ladder. Null when nothing is known. */
    fun maxReps(baseId: String, context: CoachContext): Double? {
        val base = context.catalog[baseId] ?: return null
        val steps = LADDERS[baseId] ?: listOf(Step(baseId, base.bodyweightFraction, 0.0))
        val fromTraining = steps.flatMap { step ->
            context.history.filter { it.exerciseId == step.id && it.reps > 0 }.map { baseReps(it, step.factor, base) }
        }
        val fromMarks = context.marks
            .filter { it.exerciseId == baseId && it.recordedAt >= context.now - TierCalculator.STRENGTH_WINDOW }
            .mapNotNull { BaselineEvaluator.referenceReps(it, base, context.profile.weightKg) }
        return (fromTraining + fromMarks).maxOrNull()
    }

    private fun baseReps(set: PerformedSet, factor: Double?, base: Exercise): Double {
        val lifted = (factor ?: 0.0) * set.bodyWeightKg + set.weightKg
        val maximum = lifted * (1 + (set.reps + set.rir) / EPLEY_REPS)
        return (EPLEY_REPS * (maximum / (base.bodyweightFraction * set.bodyWeightKg) - 1)).coerceAtLeast(0.0)
    }

    /** Chooses the step that suits the user and how many repetitions to do. */
    fun step(item: CoachItem, context: CoachContext): CoachItem {
        if (item.exercise.loadType == LoadType.DURATION) return hold(item, context)
        val steps = LADDERS[item.exercise.id] ?: return item
        val maximum = maxReps(item.exercise.id, context) ?: return item
        val allowed = steps.filter { step ->
            val exercise = context.catalog[step.id] ?: return@filter false
            exercise.minExperience <= context.profile.experience || step.id == item.exercise.id
        }
        val reached = allowed.indexOfLast { maximum >= it.fromReps }.coerceAtLeast(0)
        val index = if (BiometricAdapter.bodyFat(context) >= HIGH_BODY_FAT) (reached - 1).coerceAtLeast(0) else reached // R096
        val chosen = context.catalog.getValue(allowed[index].id)
        if (chosen.id == item.exercise.id) return limitReps(item, maximum)
        if (!context.gym.has(ExerciseTraits.of(chosen).station)) {
            val other = SubstituteFinder.find(item.exercise, context).firstOrNull() ?: return item
            return item.swap(other, "R082", "Fortalece lo mismo hasta que salgan ${item.exercise.name.lowercase()}.")
        }
        return item.swap(chosen, "R081", "La versión de ${item.exercise.name.lowercase()} que mejor te va ahora.")
    }

    /** R086: many good repetitions far from failure beat a few bad ones. */
    private fun limitReps(item: CoachItem, maximum: Double): CoachItem {
        if (maximum >= LOW_MAXIMUM || item.target.range.first <= maximum * QUALITY_SHARE) return item
        val reps = (maximum * QUALITY_SHARE).toInt().coerceAtLeast(1)
        return item.copy(target = item.target.copy(range = reps..reps + 1), isShifted = true)
            .note("R086", "Pocas repeticiones y buenas: quédate lejos del fallo.")
    }

    /** R089. */
    private fun hold(item: CoachItem, context: CoachContext): CoachItem {
        val longest = context.history.filter { it.exerciseId == item.exercise.id }.maxOfOrNull { it.durationSeconds } ?: 0
        if (longest < LONG_HOLD_SECONDS) return item
        return item.note("R089", "Ya aguantas mucho: hazlo más difícil (menos apoyos o con peso) en vez de más largo.")
    }

    /** R085: weight to add when repetitions are no longer a challenge. 0 when body weight is enough. */
    fun extraLoadKg(item: CoachItem, context: CoachContext): Double {
        val exercise = item.exercise
        val traits = item.traits
        if (traits.ratio == null) return 0.0 // Moves to a harder variant instead.
        val maximum = maxReps(exercise.id, context) ?: return 0.0
        if (maximum < item.target.range.last + REPS_OVER_RANGE) return 0.0
        val body = effectiveLoadKg(exercise, context.profile.weightKg, 0.0)
        val total = LoadMath.workingWeightKg(body * (1 + maximum / EPLEY_REPS), item.target.range.first, item.target.rir)
        return LoadMath.roundDown((total * item.loadFactor - body).coerceAtLeast(0.0), exercise, context.gym.loads)
    }

    /** R088: what the machine takes off. Null in any other exercise. */
    fun assistanceKg(item: CoachItem, context: CoachContext): Double? = assistanceKg(item.exercise, item.loadKg, context.profile.weightKg)

    fun assistanceKg(exercise: Exercise, loadKg: Double?, bodyWeightKg: Double): Double? {
        val isAssisted = LADDERS.values.flatten().any { it.id == exercise.id && it.factor == null }
        return if (isAssisted && loadKg != null) (bodyWeightKg - loadKg).coerceAtLeast(0.0) else null
    }

    /** R090: so few repetitions that they only come out fresh. */
    fun isHard(item: CoachItem, context: CoachContext): Boolean =
        (item.exercise.id == "pull_up" || item.exercise.id == "dip") &&
            (maxReps(item.exercise.id, context) ?: Double.MAX_VALUE) <= HARD_MAXIMUM
}
