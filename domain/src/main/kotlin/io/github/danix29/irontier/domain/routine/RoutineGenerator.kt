package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.coach.AdherenceCoach
import io.github.danix29.irontier.domain.coach.BalanceEngine
import io.github.danix29.irontier.domain.coach.SetLimits
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.tier.TierReport
import java.time.Instant
import kotlin.math.pow

data class RoutineRequest(
    val profile: UserProfile,
    val exercises: List<Exercise>,
    val history: List<PerformedSet>,
    val now: Instant,
    val tiers: TierReport? = null,
    val drills: List<MobilityDrill> = MobilityCatalog.drills,
    val availableEquipment: Set<Equipment> = Equipment.entries.toSet(),
)

/**
 * Builds a deterministic week. Each day it repeatedly adds the exercise that covers the most missing volume,
 * with diminishing returns, so neglected muscles win over those already close to their target.
 *
 * Cost: O(days * exercises per day * catalog * muscles), a few milliseconds for the built-in catalog.
 */
class RoutineGenerator(
    private val volumePlanner: VolumePlanner = VolumePlanner(),
    private val progressionEngine: ProgressionEngine = ProgressionEngine(),
    private val warmUpPlanner: WarmUpPlanner = WarmUpPlanner(),
) {
    fun generate(request: RoutineRequest): WeeklyPlan {
        val split = splitFor(request.profile.trainingDaysPerWeek)
        val week = WeekState(volumePlanner.weeklyTargets(request.profile, request.tiers))
        val catalog = request.exercises
            .filter { it.equipment in request.availableEquipment }
            .filter { it.minExperience <= request.profile.experience }
            .sortedBy { it.id }

        val days = split.mapIndexed { index, focus ->
            val selection = selectExercises(focus, catalog, week, split.drop(index), request.profile.experience)
            val planned = selection
                .sortedBy { it.exercise.mechanic }
                .map { planExercise(it, request) }
            RoutineDay(focus, planned, warmUpPlanner.plan(planned, request.drills))
        }
        val limits = SetLimits(maxSessionSets(request.profile.experience), maxSetsPerExercise(week.targets))
        val balanced = BalanceEngine.rebalance(days, catalog, request.profile, limits)
        val weeklySets = BalanceEngine.weeklySets(balanced.map { it.exercises })
        return WeeklyPlan(
            days = balanced,
            weeklySets = weeklySets,
            belowMinimum = weeklySets.filterValues { it < VolumePlanner.MIN_WEEKLY_SETS }.keys,
        )
    }

    private fun splitFor(days: Int): List<DayFocus> = when (days) {
        2, 3 -> List(days) { DayFocus.FULL_BODY }
        4 -> listOf(DayFocus.UPPER, DayFocus.LOWER, DayFocus.UPPER, DayFocus.LOWER)
        5 -> listOf(DayFocus.UPPER, DayFocus.LOWER, DayFocus.PUSH, DayFocus.PULL, DayFocus.LOWER)
        else -> List(2) { listOf(DayFocus.PUSH, DayFocus.PULL, DayFocus.LOWER) }.flatten()
    }

    private fun selectExercises(
        focus: DayFocus,
        catalog: List<Exercise>,
        week: WeekState,
        remainingDays: List<DayFocus>,
        experience: ExperienceLevel,
    ): List<Selection> {
        val candidates = catalog.filter { it.id !in ExerciseTraits.LADDER_STEPS && focus.muscles.containsAll(it.primaryMuscles) }
        // Leaves room for the following days that train the same muscle, with some slack for whole sets.
        val dayLimits = focus.muscles.associateWith { muscle ->
            val done = week.volume.getValue(muscle)
            val missing = (week.targets.getValue(muscle) - done).coerceAtLeast(0.0)
            if (missing == 0.0) done else done + missing / remainingDays.count { muscle in it.muscles } + DAY_SLACK_SETS
        }
        val selected = mutableListOf<Selection>()
        val setOptions = MIN_SETS_PER_EXERCISE..maxSetsPerExercise(week.targets)
        var setsLeft = maxSessionSets(experience)

        while (selected.size < MAX_EXERCISES && setsLeft >= MIN_SETS_PER_EXERCISE) {
            val coveredToday = selected.map { it.exercise.primaryMuscles }.toSet()
            val best = candidates
                .filter { candidate -> selected.none { it.exercise == candidate } }
                .flatMap { exercise ->
                    setOptions.filter { it <= setsLeft }.map { Selection(exercise, it) }
                }
                .filter { week.fits(it) }
                .maxByOrNull { week.value(it, dayLimits, coveredToday) }
                ?: break
            if (week.value(best, dayLimits, coveredToday) <= 0.0) break
            week.add(best)
            selected += best
            setsLeft -= best.sets
        }
        return selected
    }

    private fun maxSessionSets(experience: ExperienceLevel): Int = when (experience) {
        ExperienceLevel.BEGINNER -> 20
        ExperienceLevel.INTERMEDIATE -> 23
        ExperienceLevel.ADVANCED -> 26
    }

    /** With little weekly volume, long exercises would leave the last days empty. */
    private fun maxSetsPerExercise(targets: Map<MuscleGroup, Int>): Int =
        if (targets.values.min() <= VolumePlanner.MIN_WEEKLY_SETS) 3 else 4

    private fun planExercise(selection: Selection, request: RoutineRequest): PlannedExercise {
        val exercise = selection.exercise
        val target = SetPrescription.targetFor(exercise, request.profile)
        return PlannedExercise(
            exercise = exercise,
            sets = selection.sets,
            target = target,
            restSeconds = SetPrescription.restSeconds(exercise, request.profile.goal),
            suggestion = progressionEngine.suggest(exercise, target, request.history, request.now),
        )
    }

    private data class Selection(val exercise: Exercise, val sets: Int)

    private class WeekState(val targets: Map<MuscleGroup, Int>) {
        val volume = MuscleGroup.entries.associateWithTo(mutableMapOf()) { 0.0 }
        private val used = mutableSetOf<String>()

        fun fits(selection: Selection): Boolean = selection.exercise.stimulus.all { (muscle, share) ->
            volume.getValue(muscle) + share * selection.sets <= VolumePlanner.MAX_WEEKLY_SETS
        }

        fun value(
            selection: Selection,
            dayLimits: Map<MuscleGroup, Double>,
            coveredToday: Set<Set<MuscleGroup>>,
        ): Double {
            val gain = selection.exercise.stimulus.entries.sumOf { (muscle, share) ->
                val before = volume.getValue(muscle)
                val after = minOf(before + share * selection.sets, dayLimits[muscle] ?: before)
                val target = targets.getValue(muscle).toDouble()
                if (after <= before) 0.0 else priority(muscle) * target * (progress(after / target) - progress(before / target))
            }
            val variety = when {
                selection.exercise.id !in used -> 1.0
                selection.exercise.mechanic == Mechanic.COMPOUND -> REPEATED_COMPOUND_FACTOR
                else -> REPEATED_ISOLATION_FACTOR
            }
            val redundancy = if (selection.exercise.primaryMuscles in coveredToday) SAME_MUSCLES_FACTOR else 1.0
            return gain * variety * redundancy - selection.sets * COST_PER_SET
        }

        fun add(selection: Selection) {
            selection.exercise.stimulus.forEach { (muscle, share) ->
                volume[muscle] = volume.getValue(muscle) + share * selection.sets
            }
            used += selection.exercise.id
        }

        /** Concave: the first sets for a muscle are worth much more than the last ones. */
        private fun progress(ratio: Double): Double = ratio.pow(DIMINISHING_RETURNS)

        private fun priority(muscle: MuscleGroup): Double = when (muscle) {
            in LARGE_MUSCLES -> 1.2
            in ISOLATION_DEPENDENT_MUSCLES -> 1.0
            in INDIRECTLY_TRAINED_MUSCLES -> 0.4
            else -> 0.7
        }
    }

    private companion object {
        const val MAX_EXERCISES = 8
        const val MIN_SETS_PER_EXERCISE = 2
        const val REPEATED_COMPOUND_FACTOR = 0.35
        const val REPEATED_ISOLATION_FACTOR = 0.8
        const val SAME_MUSCLES_FACTOR = 0.8
        const val COST_PER_SET = 0.25
        const val DIMINISHING_RETURNS = 0.5
        const val DAY_SLACK_SETS = 1.0
        val LARGE_MUSCLES = setOf(
            MuscleGroup.CHEST,
            MuscleGroup.LATS,
            MuscleGroup.QUADS,
            MuscleGroup.HAMSTRINGS,
            MuscleGroup.GLUTES,
        )

        /** Compounds barely reach these, so they need room of their own. */
        val ISOLATION_DEPENDENT_MUSCLES = setOf(MuscleGroup.CALVES, MuscleGroup.DELTS_LATERAL, MuscleGroup.CORE)

        /** Compounds already give these most of the work they need. */
        val INDIRECTLY_TRAINED_MUSCLES = setOf(
            MuscleGroup.DELTS_ANTERIOR,
            MuscleGroup.TRAPS,
            MuscleGroup.FOREARMS,
            MuscleGroup.LOWER_BACK,
        )
    }
}

/** Picks what to train today: rested muscles first and, among them, the ones left behind. */
object NextDaySelector {
    /** Index of the day, or null when no day has exercises. */
    fun select(plan: WeeklyPlan, recovery: Map<MuscleGroup, MuscleRecovery>, now: Instant): Int? = AdherenceCoach.nextDay(
        plan.days.map { day -> day.exercises.flatMapTo(mutableSetOf()) { it.exercise.primaryMuscles } },
        recovery,
        now,
    )
}
