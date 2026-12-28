package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.SetTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoutineCoachTest {
    private val coach = RoutineCoach()
    private val day = items("bench_press", "barbell_row", "pull_up", "cable_fly", "dumbbell_curl", "triceps_pushdown")
    private val marks = listOf(BaselineMark("bench_press", NOW, weightKg = 100.0, reps = 1))

    @Test
    fun `every exercise comes out with rest, tempo, breathing and a real weight`() {
        val coached = coach.coach(day, context(marks = marks))
        assertEquals(day.size, coached.items.size)
        assertTrue(coached.items.all { it.restSeconds in 45..240 && it.tempo != null })
        val bench = coached.items.single { it.exercise.id == "bench_press" }
        assertEquals(0.0, bench.loadKg!! % 2.5)
        assertNotNull(LoadMath.platesPerSide(bench.loadKg!!, bench.exercise, context().gym.loads))
        assertTrue(coached.warmUp.ramps.isNotEmpty())
        assertEquals(coached.time.totalSeconds, with(coached.time) { warmUpSeconds + workSeconds + restSeconds + setupSeconds })
    }

    @Test
    fun `the same context always gives the same routine`() {
        val context = context(marks = marks, history = block("bench_press", weeks = 4))
        assertEquals(coach.coach(day, context), coach.coach(day, context(marks = marks, history = block("bench_press", weeks = 4))))
    }

    @Test
    fun `the routine is valid for any kind of person and situation`() {
        val histories = listOf(emptyList(), block("bench_press", 9), session("pull_up", 20), session("bench_press", 1, 100.0, 3, rir = 0))
        for (sex in BiologicalSex.entries) for (goal in TrainingGoal.entries) for (level in ExperienceLevel.entries)
            for (age in listOf(15, 25, 70)) for (history in histories) for (minutes in listOf(null, 20, 45)) {
                val context = context(
                    profile(sex = sex, goal = goal, experience = level),
                    age,
                    history,
                    settings = CoachSettings(setOf(Joint.SHOULDER, Joint.LOWER_BACK), minutes),
                    today = TodayState(Readiness.LOW, isPeakMode = true),
                    occupancy = 90,
                )
                val coached = coach.coach(day, context)
                assertTrue(coached.items.isNotEmpty())
                assertEquals(coached.items.size, coached.items.map { it.exercise.id }.toSet().size)
                coached.toRoutineExercises().forEach { planned ->
                    assertTrue((planned.weightKg ?: 0.0) in 0.0..PerformedSet.MAX_WEIGHT_KG)
                }
            }
    }

    @Test
    fun `twenty-five minutes are three basics`() {
        val short = coach.coach(day, context(settings = CoachSettings(sessionMinutes = 25)))
        assertTrue(short.items.size <= 3)
        assertTrue(short.time.totalMinutes <= 25, "${short.time.totalMinutes}")
    }

    @Test
    fun `a routine written by the user keeps its exercises, sets, repetitions and rest`() {
        val written = listOf(
            item("barbell_curl", 5, SetTarget(4..6, 0)).copy(restSeconds = 200),
            item("deadlift", 1, SetTarget(1..2, 0)).copy(restSeconds = 300),
        )
        val coached = coach.detailOnly(written, context(age = 60, marks = marks))
        assertEquals(written.map { listOf(it.exercise, it.sets, it.target, it.restSeconds) }, coached.items.map { listOf(it.exercise, it.sets, it.target, it.restSeconds) })
        assertTrue(coached.items.all { it.tempo != null })
    }

    @Test
    fun `a busy station offers up to three equivalents with their weight`() {
        val context = context(marks = marks)
        val bench = coach.coach(day, context).items.single { it.exercise.id == "bench_press" }
        val options = coach.substitutes(bench, day.ids().toSet(), context)
        assertTrue(options.size in 1..3)
        assertEquals("bench_press", options.first().replaces?.id)
        assertTrue(options.all { it.traits.pattern.isPush && it.sets == bench.sets && it.restSeconds == bench.restSeconds })
        assertTrue(options.filter { it.exercise.loadType == LoadType.EXTERNAL && it.traits.ratio != null }.all { it.loadKg != null })
        assertTrue(options.none { it.exercise.id in day.ids() })
    }

    @Test
    fun `a bad day and a long absence suggest the short session`() {
        fun rules(context: CoachContext) = coach.coach(day, context).advice.map { it.rule }
        assertTrue("R071" in rules(context(today = TodayState(Readiness.LOW))))
        assertFalse("R071" in rules(context()))
        assertTrue("R008" in rules(context(history = session("bench_press", 30, 60.0))))
    }

    @Test
    fun `the tempo survives as text`() {
        assertEquals(Tempo(3, 1, 1, 0), Tempo.parse("3-1-1-0"))
        listOf("", "3-1-1", "3-1-1-x", "0-1-0-1", "10-1-1-0").forEach { assertEquals(null, Tempo.parse(it), it) }
    }

    @Test
    fun `weights are written the Spanish way`() {
        assertEquals(listOf("60", "62,5", "1,25", "0"), listOf(60.0, 62.5, 1.25, 0.0).map(::formatKg))
    }

    @Test
    fun `R006 the extra set is for the compound that really goes first`() {
        val history = (0..4).flatMap { session("lateral_raise", 1 + it * 4, 8.0) } // third week
        val plan = items("lat_pulldown", "bench_press", "lateral_raise")
        val coached = coach.coach(plan, context(history = history))
        assertEquals("bench_press", coached.items.first().exercise.id)
        assertEquals(listOf(4, 3), coached.items.filter { it.exercise.id != "lateral_raise" }.map { it.sets })
    }

    @Test
    fun `R071 the short session is one tap away and only for today`() {
        val settings = CoachSettings(sessionMinutes = 75)
        val short = coach.coach(day, context(settings = settings, today = TodayState(Readiness.LOW, isShort = true)))
        assertTrue(short.items.size <= 3 && short.time.totalMinutes <= 25)
        assertFalse(short.advice.any { it.rule == "R071" })
    }
}
