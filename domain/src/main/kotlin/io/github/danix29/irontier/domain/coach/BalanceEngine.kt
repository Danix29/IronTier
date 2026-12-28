package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.MovementPattern
import io.github.danix29.irontier.domain.catalog.ResistanceProfile
import io.github.danix29.irontier.domain.gym.TrainingTimeAdvisor
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.routine.PlannedExercise
import io.github.danix29.irontier.domain.routine.ProgressionDecision
import io.github.danix29.irontier.domain.routine.ProgressionSuggestion
import io.github.danix29.irontier.domain.routine.RoutineDay
import io.github.danix29.irontier.domain.routine.SetPrescription
import io.github.danix29.irontier.domain.routine.VolumePlanner

/**
 * @property day sets of a whole day. A full day trades sets instead of getting longer.
 * @property exercise sets of a single exercise.
 */
data class SetLimits(val day: Int = Int.MAX_VALUE, val exercise: Int = 5)

/** Proportions of the week and order of the day. Rules R021-R030. */
object BalanceEngine {
    private const val MAX_QUAD_RATIO = 1.5
    private const val MIN_SETS = 2
    private val QUAD_PATTERNS = setOf(MovementPattern.SQUAT, MovementPattern.SINGLE_LEG, MovementPattern.KNEE_EXTENSION)
    private val HAMSTRING_PATTERNS = setOf(MovementPattern.HINGE, MovementPattern.KNEE_FLEXION)

    /** @param exercises what the user can do with their equipment and level. */
    fun rebalance(
        days: List<RoutineDay>,
        exercises: List<Exercise>,
        profile: UserProfile,
        limits: SetLimits = SetLimits(),
    ): List<RoutineDay> {
        val week = days.map { it.exercises.toMutableList() }
        coverBothPulls(week, exercises, profile)
        grow(week, limits, { it.isPull }, { it.isPush }) { sets { pattern -> pattern.isPull } < sets { pattern -> pattern.isPush } } // R021
        grow(week, limits, { it in HAMSTRING_PATTERNS }, { it in QUAD_PATTERNS }) { // R022
            sets { it in QUAD_PATTERNS } > sets { it in HAMSTRING_PATTERNS } * MAX_QUAD_RATIO
        }
        return days.zip(week) { day, planned -> day.copy(exercises = planned) }
    }

    private fun List<List<PlannedExercise>>.sets(filter: (MovementPattern) -> Boolean): Int =
        flatten().filter { filter(it.pattern) }.sumOf { it.sets }

    private val PlannedExercise.pattern get() = ExerciseTraits.of(exercise).pattern

    /** Adds one set at a time to the shortest exercise of a kind while [isNeeded], never over the weekly maximum. */
    private fun grow(
        week: List<MutableList<PlannedExercise>>,
        limits: SetLimits,
        filter: (MovementPattern) -> Boolean,
        excess: (MovementPattern) -> Boolean,
        isNeeded: List<List<PlannedExercise>>.() -> Boolean,
    ) {
        while (week.isNeeded()) {
            val volume = weeklySets(week)
            val (day, index) = week
                .flatMapIndexed { day, list -> list.indices.map { day to it } }
                .filter { (day, index) -> week[day][index].let { filter(it.pattern) && it.sets < limits.exercise && it.fits(volume) } }
                .filter { (day, _) -> week[day].sumOf { it.sets } < limits.day || donor(week[day], excess, volume) != null }
                .minByOrNull { (day, index) -> week[day][index].sets } ?: return
            if (week[day].sumOf { it.sets } >= limits.day) {
                val donor = donor(week[day], excess, volume)!!
                week[day][donor] = week[day][donor].let { it.copy(sets = it.sets - 1) }
            }
            week[day][index] = week[day][index].let { it.copy(sets = it.sets + 1) }
        }
    }

    /** Longest exercise of the kind there is too much of, if its muscles can do without a set. */
    private fun donor(day: List<PlannedExercise>, excess: (MovementPattern) -> Boolean, volume: Map<MuscleGroup, Double>): Int? =
        day.indices.filter { index ->
            val planned = day[index]
            excess(planned.pattern) && planned.sets > MIN_SETS &&
                planned.exercise.primaryMuscles.all { volume.getValue(it) - 1 >= VolumePlanner.MIN_WEEKLY_SETS }
        }.maxByOrNull { day[it].sets }

    private fun PlannedExercise.fits(volume: Map<MuscleGroup, Double>): Boolean =
        exercise.stimulus.all { (muscle, share) -> volume.getValue(muscle) + share <= VolumePlanner.MAX_WEEKLY_SETS }

    fun weeklySets(days: List<List<PlannedExercise>>): Map<MuscleGroup, Double> {
        val volume = MuscleGroup.entries.associateWithTo(mutableMapOf()) { 0.0 }
        for (planned in days.flatten()) {
            planned.exercise.stimulus.forEach { (muscle, share) -> volume[muscle] = volume.getValue(muscle) + share * planned.sets }
        }
        return volume
    }

    /** R023: only when a pull is repeated, so nothing is lost. */
    private fun coverBothPulls(week: List<MutableList<PlannedExercise>>, exercises: List<Exercise>, profile: UserProfile) {
        val pulls = week.flatten().filter { it.pattern.isPull }
        val missing = when {
            pulls.size < 2 -> return
            pulls.none { it.pattern == MovementPattern.VERTICAL_PULL } -> MovementPattern.VERTICAL_PULL
            pulls.none { it.pattern == MovementPattern.HORIZONTAL_PULL } -> MovementPattern.HORIZONTAL_PULL
            else -> return
        }
        val used = week.flatten().map { it.exercise.id }
        val other = exercises
            .filter { it.id !in ExerciseTraits.LADDER_STEPS && it.id !in used && it.minExperience <= profile.experience }
            .filter { ExerciseTraits.of(it).pattern == missing }
            .minByOrNull { ExerciseTraits.of(it).neuralDemand } ?: return
        val day = week.last { list -> list.any { it.pattern.isPull } }
        val index = day.indexOfLast { it.pattern.isPull }
        val target = SetPrescription.targetFor(other, profile)
        day[index] = day[index].copy(
            exercise = other,
            target = target,
            suggestion = ProgressionSuggestion(null, target.range.first, ProgressionDecision.CALIBRATE),
        )
    }

    /**
     * Picks the best next exercise again and again. Cost O(n^2) with at most a dozen exercises.
     * Points are own judgement; what matters is their order of magnitude.
     */
    fun order(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val remaining = items.toMutableList()
        val ordered = mutableListOf<CoachItem>()
        val favourite = if (context.today.readiness == Readiness.LOW) mostPractised(items, context) else null
        while (remaining.isNotEmpty()) {
            val next = remaining.maxBy { score(it, ordered, remaining, context, favourite) }
            remaining.remove(next)
            ordered += next
        }
        return ordered.endWithAccessory()
    }

    private fun score(
        item: CoachItem,
        ordered: List<CoachItem>,
        remaining: List<CoachItem>,
        context: CoachContext,
        favourite: CoachItem?,
    ): Double {
        val traits = item.traits
        val previous = ordered.lastOrNull()
        val others = remaining.filter { it !== item }
        var score = traits.neuralDemand * 10.0 // R024
        if (previous != null) {
            if (previous.exercise.primaryMuscles.any { it in item.exercise.primaryMuscles }) score -= 15 // R025
            if (previous.traits.isAxial && traits.isAxial) score -= 25 // R028
            if (previous.traits.station.zone == traits.station.zone) score += 3 // R045
        }
        val isShorter = others.any { it.exercise.primaryMuscles == item.exercise.primaryMuscles && it.traits.profile < traits.profile }
        if (isShorter && traits.profile != ResistanceProfile.LENGTHENED) score -= 4 // R026
        val needsGripLater = others.any { it.traits.pattern.isPull || it.traits.pattern == MovementPattern.HINGE }
        if (traits.pattern == MovementPattern.GRIP && needsGripLater) score -= 100 // R029
        if (traits.pattern == MovementPattern.TRUNK_FLEXION && others.any { it.traits.isAxial }) score -= 100 // R030
        if (CalisthenicsLadder.isHard(item, context)) score += 30 // R090
        if (context.today.isPeakMode) { // R046
            score -= 30 * TrainingTimeAdvisor.wait(context.gym, traits.station, context.occupancy ?: 100)
        }
        if (previous == null && item === favourite) score += 40 // R077
        return score
    }

    private fun mostPractised(items: List<CoachItem>, context: CoachContext): CoachItem? =
        items.maxByOrNull { context.sessionsOf(it.exercise).size }?.takeIf { context.sessionsOf(it.exercise).isNotEmpty() }

    /** R079. */
    private fun List<CoachItem>.endWithAccessory(): List<CoachItem> {
        if (isEmpty() || last().exercise.mechanic == Mechanic.ISOLATION) return this
        val accessory = lastOrNull { it.exercise.mechanic == Mechanic.ISOLATION } ?: return this
        return filter { it !== accessory } + accessory
    }

    /** R027. */
    fun describe(item: CoachItem): CoachItem =
        if (item.traits.isUnilateral) item.note("R027", "Empieza por el lado débil e iguala las repeticiones con el otro.") else item
}
