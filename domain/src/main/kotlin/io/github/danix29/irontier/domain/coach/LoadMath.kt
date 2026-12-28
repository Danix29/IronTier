package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.body.BaselineEvaluator
import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.gym.GymLoads
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.routine.ProgressionDecision
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.tier.OneRepMax
import io.github.danix29.irontier.domain.tier.TierCalculator
import kotlin.math.floor

/** Exact weights: from the estimated maximum to the plates of each side. Rules R051-R060. */
object LoadMath {
    private const val EPLEY_REPS = 30.0
    private const val TOLERANCE = 1e-6
    private const val SMALLEST_KG = 0.01
    private const val BIG_JUMP = 0.10
    private const val EXTRA_REPS = 3
    private const val LIGHT_DAY = 0.93
    private const val BACK_OFF = 0.9
    private const val MARK_MARGIN = 0.9
    private const val RELATED_MARGIN = 0.9
    private const val RECENT_SESSIONS = 4
    private const val RELIABLE_REPS = 12
    private const val MOST_COMPARABLE_REPS = 50
    private const val PLATE_LOADED_STEP_KG = 5.0
    private val ONE_DUMBBELL = setOf("dumbbell_row", "goblet_squat", "overhead_triceps_extension")
    private val progression = ProgressionEngine()

    /** @property max heaviest load of the gym or, without a limit, the heaviest one that can be saved. */
    private data class Scale(val min: Double, val step: Double, val max: Double = PerformedSet.MAX_WEIGHT_KG)

    private fun scaleOf(exercise: Exercise, loads: GymLoads): Scale = when {
        exercise.loadType != LoadType.EXTERNAL -> Scale(0.0, loads.platesKg.min() * 2)
        exercise.equipment == Equipment.DUMBBELL -> {
            val hands = dumbbells(exercise)
            val step = loads.dumbbellStepKg * hands
            Scale(step, step, loads.dumbbellMaxKg * hands) // R060
        }
        ExerciseTraits.of(exercise).station == Station.LEG_PRESS -> Scale(PLATE_LOADED_STEP_KG, PLATE_LOADED_STEP_KG)
        else -> Scale(loads.stackStepKg, loads.stackStepKg)
    }

    /** Dumbbells used at once; the load is always their total. 0 for other equipment. */
    fun dumbbells(exercise: Exercise): Int = when {
        exercise.equipment != Equipment.DUMBBELL -> 0
        exercise.id in ONE_DUMBBELL -> 1
        else -> 2
    }

    private fun usesBar(exercise: Exercise) = exercise.loadType == LoadType.EXTERNAL && exercise.equipment == Equipment.BARBELL

    /** R051, R053 and R054: the heaviest load that exists without going over [kg], or the lightest one. */
    fun roundDown(kg: Double, exercise: Exercise, loads: GymLoads): Double {
        require(kg.isFinite()) { "kg must be a number, was $kg" }
        if (usesBar(exercise)) return loads.barKg + 2 * loads.side.atMost((kg - loads.barKg) / 2)
        val scale = scaleOf(exercise, loads)
        val steps = floor((kg.coerceAtMost(scale.max) - scale.min) / scale.step + TOLERANCE).coerceAtLeast(0.0)
        return scale.min + steps * scale.step
    }

    /** The next load above [kg], or null when it is already the heaviest one. */
    fun nextUp(kg: Double, exercise: Exercise, loads: GymLoads): Double? {
        if (usesBar(exercise)) {
            return if (kg < loads.barKg) loads.barKg else loads.side.over((kg - loads.barKg) / 2)?.let { loads.barKg + 2 * it }
        }
        val scale = scaleOf(exercise, loads)
        if (kg < scale.min) return scale.min
        val next = scale.min + (floor((kg - scale.min) / scale.step + TOLERANCE) + 1) * scale.step
        return next.takeIf { it <= scale.max + TOLERANCE }
    }

    /** The load below [kg], for the minus button. */
    fun nextDown(kg: Double, exercise: Exercise, loads: GymLoads): Double =
        roundDown(kg - SMALLEST_KG, exercise, loads).takeIf { it < kg } ?: kg

    /** R052: plates for each side of the bar, heaviest first. Null when the exercise does not use one. */
    fun platesPerSide(kg: Double, exercise: Exercise, loads: GymLoads): List<Double>? {
        if (exercise.equipment != Equipment.BARBELL || kg < loads.barKg) return null
        return loads.side.platesFor((kg - loads.barKg) / 2)
    }

    /** R057: Epley solved for the load. */
    fun workingWeightKg(oneRepMaxKg: Double, reps: Int, rir: Int): Double {
        val toFailure = reps + rir
        return if (toFailure <= 1) oneRepMaxKg else oneRepMaxKg / (1 + toFailure / EPLEY_REPS)
    }

    fun oneRepMaxKg(set: PerformedSet, exercise: Exercise): Double? =
        if (set.reps == 0) null else OneRepMax.epley(CalisthenicsLadder.effectiveLoadKg(exercise, set.bodyWeightKg, set.weightKg), set.reps, set.rir)

    /**
     * What a set would be worth as a single repetition, crediting every repetition up to [mostReps]. Beyond a dozen it says
     * little about the real maximum, but it still tells whether one set was better than another.
     */
    fun effortKg(set: PerformedSet, exercise: Exercise, mostReps: Int = MOST_COMPARABLE_REPS): Double? =
        if (set.reps == 0) {
            null
        } else {
            CalisthenicsLadder.effectiveLoadKg(exercise, set.bodyWeightKg, set.weightKg) *
                (1 + (set.reps + set.rir).coerceAtMost(mostReps) / EPLEY_REPS)
        }

    /** What the last sessions and the marks say. Training wins over a mark of the same exercise. */
    internal fun knownMaxes(context: CoachContext): Map<String, Double> {
        val fromMarks = context.marks
            .filter { it.recordedAt >= context.now - TierCalculator.STRENGTH_WINDOW }
            .mapNotNull { mark ->
                val exercise = context.catalog[mark.exerciseId] ?: return@mapNotNull null
                BaselineEvaluator.oneRepMaxKg(mark, exercise, context.profile.weightKg)?.let { mark.exerciseId to it }
            }.toMap()
        val fromTraining = context.sessions.mapNotNull { (id, sessions) ->
            val exercise = context.catalog[id] ?: return@mapNotNull null
            sessions.takeLast(RECENT_SESSIONS).flatten().mapNotNull { oneRepMaxKg(it, exercise) }.maxOrNull()?.let { id to it }
        }.toMap()
        return fromMarks + fromTraining
    }

    /**
     * R059: first load of an exercise that was never done here, from its own mark or from exercises for the same
     * muscles. Null when nothing related is known.
     */
    fun startingLoadKg(exercise: Exercise, target: SetTarget, context: CoachContext): Double? {
        val own = context.maxes[exercise.id]
        val maximum = own ?: relatedMaxKg(exercise, context) ?: return null
        val margin = if (own != null) MARK_MARGIN else MARK_MARGIN * RELATED_MARGIN
        return workingWeightKg(maximum, target.range.first, target.rir) * margin
    }

    private fun relatedMaxKg(exercise: Exercise, context: CoachContext): Double? {
        val ratio = ExerciseTraits.of(exercise).ratio ?: return null
        val sex = context.profile.sex
        val estimates = context.maxes.mapNotNull { (id, max) ->
            val other = context.catalog[id]?.takeIf { it.primaryMuscles.any { muscle -> muscle in exercise.primaryMuscles } }
            val from = other?.let { ExerciseTraits.of(it).ratio } ?: return@mapNotNull null
            max * (ratio.proportion * ratio.anchor.masterRatio(sex)) / (from.proportion * from.anchor.masterRatio(sex))
        }
        return if (estimates.isEmpty()) null else estimates.average()
    }

    /** Fills in the load, the repetitions to aim for and why. */
    fun assign(item: CoachItem, context: CoachContext): CoachItem = when (item.exercise.loadType) {
        LoadType.DURATION -> {
            val suggestion = progression.suggest(item.exercise, item.target, context.history, context.now)
            // R089: past a minute and a half, more seconds are no longer more strength.
            val seconds = (suggestion.targetAmount * item.loadFactor).toInt().coerceAtMost(CalisthenicsLadder.LONG_HOLD_SECONDS)
            item.copy(loadKg = null, targetAmount = seconds, decision = suggestion.decision)
        }
        LoadType.BODYWEIGHT -> {
            val suggestion = progression.suggest(item.exercise, item.target, context.history, context.now)
            val extra = CalisthenicsLadder.extraLoadKg(item, context)
            // Body weight cannot be reduced, so an easy day is one with fewer repetitions.
            val isEasy = item.loadFactor < 1.0
            val amount = if (extra > 0 || isEasy) item.target.range.first else suggestion.targetAmount.coerceIn(item.target.range)
            item.copy(loadKg = extra, targetAmount = amount, decision = suggestion.decision)
        }
        LoadType.EXTERNAL -> assignExternal(item, context)
    }

    private fun assignExternal(item: CoachItem, context: CoachContext): CoachItem {
        val exercise = item.exercise
        val loads = context.gym.loads
        val sessions = comparableSessions(item, context)
        val last = sessions.lastOrNull()
        if (last == null || isOtherRange(last, item)) return calculated(item, context)

        val lastKg = last.maxOf { it.weightKg }
        val lastReps = last.filter { it.weightKg == lastKg }.minOf { it.reps }
        val suggestion = progression.suggest(exercise, item.target, sessions.flatten(), context.now)
        val planned = item.copy(targetAmount = suggestion.targetAmount.coerceIn(item.target.range), decision = suggestion.decision)
        if (suggestion.decision != ProgressionDecision.INCREASE_LOAD) return planned.finish(suggestion.weightKg ?: lastKg, lastKg, context)

        // R088: less help is not a jump, because the body still weighs the same.
        if (CalisthenicsLadder.isAssisted(exercise)) return planned.finish(CalisthenicsLadder.withLessHelpKg(lastKg, exercise, loads), lastKg, context)

        val next = nextUp(lastKg, exercise, loads)
        val isBigJump = next == null || (next - lastKg) / lastKg > BIG_JUMP + TOLERANCE
        if (isBigJump && (next == null || lastReps < item.target.range.last + EXTRA_REPS)) {
            // R055 and R060: the material has no smaller jump, so repetitions grow first.
            val range = item.target.range.first..maxOf(item.target.range.last + EXTRA_REPS, lastReps + 1)
            return planned.copy(target = item.target.copy(range = range), targetAmount = lastReps + 1, decision = ProgressionDecision.ADD_REPS)
                .let {
                    if (next == null) {
                        it.note("R060", "Ya usas lo más pesado que hay: ahora crecen las repeticiones.")
                    } else {
                        it.note("R055", "El siguiente peso supone un salto grande: antes, más repeticiones.")
                    }
                }
                .finish(lastKg, lastKg, context)
        }
        // R056 and R039: a second step when the exercise takes it and it is still within ten percent.
        val second = next!!.takeIf { progression.stepsUp(exercise) > 1 }?.let { nextUp(it, exercise, loads) }
        val increased = second?.takeIf { it <= JointGuard.capIncrease(lastKg, it) + TOLERANCE } ?: next
        return planned.finish(increased, lastKg, context)
    }

    /** Light days and deloads are not a step back: next to a recent heavier session they do not count. */
    private fun comparableSessions(item: CoachItem, context: CoachContext): List<List<PerformedSet>> {
        val sessions = context.sessionsOf(item.exercise).map { sets -> sets.filter { it.reps > 0 } }.filter { it.isNotEmpty() }
        if (item.isShifted) return sessions.filter { session -> session.minOf { it.reps } >= item.target.range.first - 1 }
        val heaviest = sessions.takeLast(RECENT_SESSIONS).maxByOrNull { session -> session.maxOf { it.weightKg } } ?: return emptyList()
        val heaviestKg = heaviest.maxOf { it.weightKg }
        val repsThen = heaviest.filter { it.weightKg == heaviestKg }.minOf { it.reps }
        return sessions.filter { session ->
            val kg = session.maxOf { it.weightKg }
            kg >= heaviestKg * LIGHT_DAY || session.minOf { it.reps } < repsThen
        }
    }

    private fun isOtherRange(session: List<PerformedSet>, item: CoachItem): Boolean {
        val kg = session.maxOf { it.weightKg }
        val reps = session.filter { it.weightKg == kg }.minOf { it.reps }
        return kg == 0.0 || reps > item.target.range.last + EXTRA_REPS || reps < item.target.range.first - EXTRA_REPS
    }

    private fun calculated(item: CoachItem, context: CoachContext): CoachItem {
        val lastKg = context.sessionsOf(item.exercise).lastOrNull()?.maxOf { it.weightKg }?.takeIf { it > 0 }
        // R057: with long sets on both sides, as many repetitions are credited as will be asked for.
        val toFailure = item.target.range.first + item.target.rir
        val own = context.sessionsOf(item.exercise).takeLast(RECENT_SESSIONS).flatten()
            .mapNotNull { effortKg(it, item.exercise, maxOf(RELIABLE_REPS, toFailure)) }.maxOrNull()
        if (lastKg != null && own != null) {
            val working = workingWeightKg(own, item.target.range.first, item.target.rir)
            return item.copy(targetAmount = item.target.range.first, decision = ProgressionDecision.ADD_REPS)
                .finish(JointGuard.capIncrease(lastKg, working), null, context)
        }
        val start = startingLoadKg(item.exercise, item.target, context) ?: return item.copy(loadKg = null)
        return item.note("R059", "Peso inicial calculado con tus marcas. Ajústalo si se te queda corto o largo.").finish(start, null, context)
    }

    /** Applies the reductions of the day and rounds. A weight the user already lifted is loadable, whatever the profile says. */
    private fun CoachItem.finish(kg: Double, lastKg: Double?, context: CoachContext): CoachItem {
        val reduced = kg * loadFactor
        val rounded = roundDown(reduced, exercise, context.gym.loads)
        val load = if (lastKg != null && reduced >= lastKg) maxOf(rounded, lastKg) else rounded
        return copy(loadKg = load, backOffKg = backOffKg(load, exercise, sets, context.profile.goal, context.gym.loads))
    }

    /** R058: with a strength goal, the load after the first set. Null when every set is the same. */
    fun backOffKg(kg: Double, exercise: Exercise, sets: Int, goal: TrainingGoal, loads: GymLoads): Double? {
        val applies = goal == TrainingGoal.STRENGTH && exercise.mechanic == Mechanic.COMPOUND &&
            exercise.loadType == LoadType.EXTERNAL && sets >= 3
        return if (applies) roundDown(kg * BACK_OFF, exercise, loads).takeIf { it < kg } else null
    }
}
