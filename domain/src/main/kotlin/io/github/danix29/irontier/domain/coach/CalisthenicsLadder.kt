package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.body.BaselineEvaluator
import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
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
    private const val HELP_STEP_KG = 5.0
    const val LONG_HOLD_SECONDS = 90

    /** R087. */
    fun effectiveLoadKg(exercise: Exercise, bodyWeightKg: Double, extraKg: Double): Double =
        exercise.bodyweightFraction * bodyWeightKg + extraKg

    /** Strict repetitions to failure of the base exercise, from any step of its ladder. Null when nothing is known. */
    fun maxReps(baseId: String, context: CoachContext): Double? {
        val base = context.catalog[baseId]?.takeIf { it.bodyweightFraction > 0 } ?: return null
        val steps = LADDERS[baseId] ?: listOf(Step(baseId, base.bodyweightFraction, 0.0))
        val fromTraining = steps.flatMap { step ->
            context.history.filter { it.exerciseId == step.id && it.reps > 0 }.map { baseReps(it.weightKg, it.bodyWeightKg, it.reps + it.rir, step.factor, base) }
        }
        val fromMarks = context.marks
            .filter { it.recordedAt >= context.now - TierCalculator.STRENGTH_WINDOW }
            .mapNotNull { mark ->
                val step = steps.firstOrNull { it.id == mark.exerciseId }
                when {
                    mark.exerciseId == baseId -> BaselineEvaluator.referenceReps(mark, base, context.profile.weightKg)
                    step == null || mark.reps == 0 -> null
                    else -> baseReps(mark.weightKg, context.profile.weightKg, mark.reps, step.factor, base)
                }
            }
        return (fromTraining + fromMarks).maxOrNull()
    }

    private fun baseReps(weightKg: Double, bodyWeightKg: Double, toFailure: Int, factor: Double?, base: Exercise): Double {
        val lifted = (factor ?: 0.0) * bodyWeightKg + weightKg
        val maximum = lifted * (1 + toFailure / EPLEY_REPS)
        return (EPLEY_REPS * (maximum / (base.bodyweightFraction * bodyWeightKg) - 1)).coerceAtLeast(0.0)
    }

    /** The step of each exercise of a day, without repeating any. */
    fun steps(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        return items.map { item -> step(item, context, taken).also { taken += it.exercise.id } }
    }

    /** Chooses the step that suits the user and how many repetitions to do. */
    fun step(item: CoachItem, context: CoachContext, taken: Set<String> = emptySet()): CoachItem {
        if (item.exercise.loadType == LoadType.DURATION) return hold(item, context)
        val steps = LADDERS[item.exercise.id] ?: return item
        val maximum = maxReps(item.exercise.id, context)
        val isHeavier = BiometricAdapter.bodyFat(context) >= HIGH_BODY_FAT // R096
        if (maximum == null && !isHeavier) return item
        val allowed = steps.filter { suitsLevel(it, context) || it.id == item.exercise.id }
        val reached = allowed.indexOfLast { if (maximum == null) it.id == item.exercise.id else maximum >= it.fromReps }.coerceAtLeast(0)
        val index = if (isHeavier) (reached - 1).coerceAtLeast(0) else reached
        val chosen = allowed.take(index + 1).lastOrNull { isAvailable(it, context) }?.takeIf { it.id == item.exercise.id || it.id !in taken }
        if (chosen == null) {
            val other = SubstituteFinder.find(item.exercise, context, taken).firstOrNull() ?: return item
            return item.swap(other, "R082", "Fortalece lo mismo hasta que salgan ${item.exercise.name.lowercase()}.")
        }
        val stepped = if (chosen.id == item.exercise.id) {
            item
        } else {
            item.swap(context.catalog.getValue(chosen.id), "R081", "La versión de ${item.exercise.name.lowercase()} que mejor te va ahora.")
        }
        // With help or with dumbbells it is the load that adapts, not the repetitions.
        if (maximum == null || chosen.factor == null || stepped.exercise.loadType != LoadType.BODYWEIGHT) return stepped
        val base = steps.first { it.id == item.exercise.id }.factor ?: return stepped
        return limitReps(stepped, EPLEY_REPS * (base * (1 + maximum / EPLEY_REPS) / chosen.factor - 1))
    }

    private fun suitsLevel(step: Step, context: CoachContext): Boolean =
        context.catalog[step.id]?.let { it.minExperience <= context.profile.experience } == true

    private fun isAvailable(step: Step, context: CoachContext): Boolean {
        val exercise = context.catalog[step.id] ?: return false
        return exercise.equipment in context.equipment && context.gym.has(ExerciseTraits.of(exercise).station)
    }

    /** R086: many good repetitions far from failure beat a few bad ones. */
    private fun limitReps(item: CoachItem, maximum: Double): CoachItem {
        if (maximum >= LOW_MAXIMUM || item.target.range.first <= maximum * QUALITY_SHARE) return item
        val reps = (maximum * QUALITY_SHARE).toInt().coerceAtLeast(1)
        return item.copy(target = item.target.copy(range = reps..reps + 1), isShifted = true, isAtLimit = true)
            .note("R086", "Pocas repeticiones y buenas: quédate lejos del fallo.")
    }

    /** R089. */
    private fun hold(item: CoachItem, context: CoachContext): CoachItem {
        val id = item.exercise.id
        val longest = context.history.filter { it.exerciseId == id }.map { it.durationSeconds } +
            context.marks.filter { it.exerciseId == id }.map { it.durationSeconds }
        if ((longest.maxOrNull() ?: 0) < LONG_HOLD_SECONDS) return item
        val harder = SubstituteFinder.find(item.exercise, context) { _, traits -> traits.pattern == item.traits.pattern }
            .maxByOrNull { ExerciseTraits.of(it).neuralDemand }?.let { " o cámbialo por ${it.name}" }
        return item.note("R089", "Ya aguantas mucho: añade peso${harder.orEmpty()} en vez de más segundos.")
    }

    /** R085: weight to add when repetitions are no longer a challenge. 0 when body weight is enough. */
    fun extraLoadKg(item: CoachItem, context: CoachContext): Double {
        val exercise = item.exercise
        if (exercise.mechanic != Mechanic.COMPOUND || hasHarderStep(exercise, context)) return 0.0
        val maximum = maxReps(exercise.id, context) ?: return 0.0
        if (maximum < item.target.range.last + REPS_OVER_RANGE) return 0.0
        val body = effectiveLoadKg(exercise, context.profile.weightKg, 0.0)
        val total = LoadMath.workingWeightKg(body * (1 + maximum / EPLEY_REPS), item.target.range.first, item.target.rir)
        // R039: the body is part of the load, so ten percent of both.
        val last = body + (context.sessionsOf(exercise).lastOrNull()?.maxOf { it.weightKg } ?: 0.0)
        return LoadMath.roundDown((JointGuard.capIncrease(last, total) * item.loadFactor - body).coerceAtLeast(0.0), exercise, context.gym.loads)
    }

    /** Then it moves up the ladder instead of adding weight. */
    private fun hasHarderStep(exercise: Exercise, context: CoachContext): Boolean {
        val steps = LADDERS.values.firstOrNull { steps -> steps.any { it.id == exercise.id } } ?: return false
        return steps.dropWhile { it.id != exercise.id }.drop(1).any { suitsLevel(it, context) && isAvailable(it, context) }
    }

    /** R088: what the machine takes off. Null in any other exercise. */
    fun assistanceKg(item: CoachItem, context: CoachContext): Double? = assistanceKg(item.exercise, item.loadKg, context.profile.weightKg)

    fun assistanceKg(exercise: Exercise, loadKg: Double?, bodyWeightKg: Double): Double? {
        return if (isAssisted(exercise) && loadKg != null) (bodyWeightKg - loadKg).coerceAtLeast(0.0) else null
    }

    fun isAssisted(exercise: Exercise): Boolean = LADDERS.values.any { steps -> steps.any { it.id == exercise.id && it.factor == null } }

    /** R088: five kilos less of help, or the smallest step of the machine when it is bigger. */
    fun withLessHelpKg(liftedKg: Double, exercise: Exercise, loads: GymLoads): Double =
        LoadMath.roundDown(liftedKg + HELP_STEP_KG, exercise, loads).takeIf { it > liftedKg } ?: LoadMath.nextUp(liftedKg, exercise, loads) ?: liftedKg

    /** R090: so few repetitions that they only come out fresh. */
    fun isHard(item: CoachItem, context: CoachContext): Boolean =
        (item.exercise.id == "pull_up" || item.exercise.id == "dip") &&
            (maxReps(item.exercise.id, context) ?: Double.MAX_VALUE) <= HARD_MAXIMUM
}
