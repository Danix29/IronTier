package io.github.danix29.irontier.domain.routine

import io.github.danix29.irontier.domain.CUSTOM_CURL
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.daysAgo
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.recovery.RecoveryStatus
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource

class RoutineGeneratorTest {
    private val generator = RoutineGenerator()

    private fun generate(
        profile: UserProfile = profile(),
        history: List<PerformedSet> = emptyList(),
        equipment: Set<Equipment> = Equipment.entries.toSet(),
        exercises: List<io.github.danix29.irontier.domain.model.Exercise> = ExerciseCatalog.exercises,
    ) = generator.generate(RoutineRequest(profile, exercises, history, NOW, availableEquipment = equipment))

    private fun forEveryProfile(check: (UserProfile, WeeklyPlan) -> Unit) {
        for (days in UserProfile.TRAINING_DAYS_RANGE) for (experience in ExperienceLevel.entries) for (goal in TrainingGoal.entries) {
            val profile = profile(experience = experience, goal = goal, trainingDaysPerWeek = days)
            check(profile, generate(profile))
        }
    }

    @ParameterizedTest
    @CsvSource(
        "2, FULL_BODY FULL_BODY",
        "3, FULL_BODY FULL_BODY FULL_BODY",
        "4, UPPER LOWER UPPER LOWER",
        "5, UPPER LOWER PUSH PULL LOWER",
        "6, PUSH PULL LOWER PUSH PULL LOWER",
    )
    fun `the split follows the available days`(days: Int, split: String) {
        assertEquals(split.split(" "), generate(profile(trainingDaysPerWeek = days)).days.map { it.focus.name })
    }

    @Test
    fun `every muscle is trained at least twice a week in the split`() {
        for (days in UserProfile.TRAINING_DAYS_RANGE) {
            val split = generate(profile(trainingDaysPerWeek = days)).days.map { it.focus }
            for (muscle in MuscleGroup.entries) {
                assertTrue(split.count { muscle in it.muscles } >= 2, "$muscle with $days days")
            }
        }
    }

    @Test
    fun `no muscle ever exceeds twenty weekly sets`() = forEveryProfile { profile, plan ->
        assertTrue(plan.weeklySets.values.all { it <= 20.0 }, "${plan.weeklySets} $profile")
    }

    @Test
    fun `sessions stay within a realistic length`() = forEveryProfile { profile, plan ->
        for (day in plan.days) {
            assertTrue(day.exercises.size in 3..8, "${day.exercises.size} exercises $profile")
            assertTrue(day.exercises.sumOf { it.sets } <= 26, "$profile")
            val maxSets = if (profile.experience == ExperienceLevel.BEGINNER) 3 else 4
            assertTrue(day.exercises.all { it.sets in 2..maxSets }, "$profile")
        }
    }

    @Test
    fun `every muscle receives some work`() = forEveryProfile { profile, plan ->
        assertTrue(plan.weeklySets.values.all { it > 0.0 }, "${plan.weeklySets} $profile")
    }

    @Test
    fun `large muscles reach the minimum with four or more days`() = forEveryProfile { profile, plan ->
        if (profile.trainingDaysPerWeek >= 4) {
            val large = setOf(MuscleGroup.CHEST, MuscleGroup.LATS, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES)
            assertEquals(emptySet<MuscleGroup>(), large intersect plan.belowMinimum, "${plan.weeklySets} $profile")
        }
    }

    @Test
    fun `reported volume matches the exercises`() = forEveryProfile { _, plan ->
        for (muscle in MuscleGroup.entries) {
            val actual = plan.days.flatMap { it.exercises }.sumOf { it.sets * (it.exercise.stimulus[muscle] ?: 0.0) }
            assertEquals(actual, plan.weeklySets.getValue(muscle), 1e-9)
            assertEquals(actual < 10.0, muscle in plan.belowMinimum)
        }
    }

    @Test
    fun `a day never repeats an exercise and starts with compounds`() = forEveryProfile { _, plan ->
        for (day in plan.days) {
            assertEquals(day.exercises.size, day.exercises.distinctBy { it.exercise.id }.size)
            assertEquals(day.exercises.sortedBy { it.exercise.mechanic }, day.exercises)
        }
    }

    @Test
    fun `heavy deadlifts are not repeated every leg day`() = forEveryProfile { profile, plan ->
        val sets = plan.days.flatMap { it.exercises }.filter { it.exercise.id == "deadlift" }.sumOf { it.sets }

        assertTrue(sets <= 6, "$sets deadlift sets $profile")
    }

    @Test
    fun `exercises only target muscles of their day`() = forEveryProfile { _, plan ->
        for (day in plan.days) {
            assertTrue(day.exercises.all { day.focus.muscles.containsAll(it.exercise.primaryMuscles) })
        }
    }

    @Test
    fun `the same request always gives the same plan`() {
        assertEquals(generate(), generate(exercises = ExerciseCatalog.exercises.reversed()))
    }

    @ParameterizedTest
    @EnumSource(Equipment::class)
    fun `only available equipment is used`(equipment: Equipment) {
        val plan = generate(equipment = setOf(equipment))

        assertTrue(plan.days.flatMap { it.exercises }.all { it.exercise.equipment == equipment })
    }

    @Test
    fun `exercises above the user level are never proposed`() = forEveryProfile { profile, plan ->
        val tooHard = plan.days.flatMap { it.exercises }.map { it.exercise }.filter { it.minExperience > profile.experience }

        assertEquals(emptyList<Any>(), tooHard, "$profile")
    }

    @Test
    fun `beginners are not offered unassisted pull-ups or dips but intermediates are`() {
        val demanding = setOf("pull_up", "chin_up", "dip", "nordic_curl")
        fun offered(level: ExperienceLevel) = generate(profile(experience = level)).days
            .flatMap { it.exercises }.map { it.exercise.id }.toSet() intersect demanding

        assertEquals(emptySet<String>(), offered(ExperienceLevel.BEGINNER))
        assertTrue(offered(ExperienceLevel.INTERMEDIATE).isNotEmpty())
    }

    @Test
    fun `without exercises the plan is empty and says what is missing`() {
        val plan = generate(exercises = emptyList())

        assertEquals(4, plan.days.size)
        assertTrue(plan.days.all { it.exercises.isEmpty() })
        assertEquals(MuscleGroup.entries.toSet(), plan.belowMinimum)
    }

    @Test
    fun `custom exercises are eligible`() {
        val plan = generate(exercises = listOf(CUSTOM_CURL))

        assertTrue(plan.days.any { day -> day.exercises.any { it.exercise == CUSTOM_CURL } })
    }

    @Test
    fun `previous performance sets the suggested load`() {
        val first = generate().days.flatMap { it.exercises }.first { it.exercise.loadType == LoadType.EXTERNAL }
        val history = listOf(
            set(first.exercise, weightKg = 60.0, reps = first.target.range.last, rir = 4, at = daysAgo(3)),
        )
        val repeated = generate(history = history).days.flatMap { it.exercises }.first { it.exercise == first.exercise }

        assertNull(first.suggestion.weightKg)
        assertEquals(ProgressionDecision.INCREASE_LOAD, repeated.suggestion.decision)
        assertTrue(repeated.suggestion.weightKg!! > 60.0)
    }

    @Test
    fun `strength uses heavier compounds with longer rests`() {
        fun compound(goal: TrainingGoal) = generate(profile(goal = goal)).days.flatMap { it.exercises }
            .first { it.exercise.mechanic == Mechanic.COMPOUND && it.exercise.equipment == Equipment.BARBELL }

        assertEquals(3..6, compound(TrainingGoal.STRENGTH).target.range)
        assertEquals(180, compound(TrainingGoal.STRENGTH).restSeconds)
        assertEquals(6..10, compound(TrainingGoal.HYPERTROPHY).target.range)
        assertEquals(120, compound(TrainingGoal.HYPERTROPHY).restSeconds)
    }

    @Test
    fun `beginners stay further from failure`() {
        fun maxProximity(level: ExperienceLevel) =
            generate(profile(experience = level)).days.flatMap { it.exercises }.minOf { it.target.rir }

        assertTrue(maxProximity(ExperienceLevel.BEGINNER) > maxProximity(ExperienceLevel.INTERMEDIATE))
    }

    @Test
    fun `every training day has a warm-up`() = forEveryProfile { _, plan ->
        assertTrue(plan.days.all { it.warmUp.drills.isNotEmpty() })
    }

    @Test
    fun `the next day is the most recovered one`() {
        val plan = generate()
        val tiredUpper = MuscleGroup.entries.associateWith {
            val fatigue = if (it in DayFocus.UPPER.muscles) 0.8 else 0.0
            MuscleRecovery(fatigue, RecoveryStatus.RECOVERED, null, 0.0)
        }

        assertEquals(DayFocus.LOWER, plan.days[NextDaySelector.select(plan, tiredUpper, NOW)!!].focus)
        assertEquals(0, NextDaySelector.select(plan, emptyMap(), NOW))
    }

    @Test
    fun `there is no next day without exercises`() {
        assertNull(NextDaySelector.select(generate(exercises = emptyList()), emptyMap(), NOW))
    }
}
