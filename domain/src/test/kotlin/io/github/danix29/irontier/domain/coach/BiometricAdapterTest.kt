package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.body.BodyComposition
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.set
import io.github.danix29.irontier.domain.tier.StrengthIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BiometricAdapterTest {
    private fun rest(id: String, context: CoachContext = context(), target: SetTarget = SetTarget(6..10, 2)) =
        BiometricAdapter.restSeconds(item(id, target = target), context)

    @Test
    fun `R091 rest grows with the neural demand and the intensity`() {
        val byDemand = listOf("lateral_raise", "leg_press", "deadlift").map { rest(it) }
        assertEquals(byDemand.sorted(), byDemand)
        assertEquals(3, byDemand.toSet().size)
        assertTrue(rest("deadlift", target = SetTarget(3..5, 2)) > rest("deadlift"))
        assertTrue(rest("bench_press", context(profile(goal = TrainingGoal.STRENGTH))) > rest("bench_press"))
        assertTrue(CATALOG.keys.all { rest(it) in 45..240 && rest(it) % 5 == 0 })
    }

    @Test
    fun `R092 women rest fifteen percent less`() {
        assertEquals(0.85, rest("bench_press", context(profile(sex = BiologicalSex.FEMALE))) / rest("bench_press").toDouble(), 0.03)
    }

    @Test
    fun `R093 from forty-five there is more rest and one set less in long compounds`() {
        assertEquals(1.2, rest("bench_press", context(age = 50)) / rest("bench_press").toDouble(), 0.03)
        fun sets(count: Int, age: Int) = BiometricAdapter.adaptVolume(item("bench_press", count), context(age = age)).sets
        assertEquals(listOf(3, 3, 4), listOf(sets(4, 50), sets(3, 50), sets(4, 30)))
    }

    @Test
    fun `R094 a longer body takes ten percent more time per repetition`() {
        val item = item("back_squat").copy(tempo = Tempo(3, 1, 1, 0))
        val tall = GymLogistics.workSeconds(item, context(profile(heightCm = 195.0)))
        assertEquals(1.1, tall / GymLogistics.workSeconds(item, context()).toDouble(), 0.01)
    }

    @Test
    fun `R095 in recomposition accessories lose a set and nothing loses weight`() {
        val deficit = context(profile(goal = TrainingGoal.RECOMPOSITION))
        val fly = BiometricAdapter.adaptVolume(item("cable_fly", 3), deficit)
        assertEquals(2, fly.sets)
        assertEquals(1.0, fly.loadFactor)
        assertEquals(3, BiometricAdapter.adaptVolume(item("bench_press", 3), deficit).sets)
    }

    @Test
    fun `R096 with thirty percent of body fat calisthenics starts one step earlier`() {
        val history = session("push_up", 3, reps = 15, rir = 0)
        fun step(fat: Double) = CalisthenicsLadder
            .step(item("push_up"), context(profile().copy(bodyFatPercent = fat), history = history)).exercise.id
        assertEquals("push_up", step(15.0))
        assertEquals("incline_push_up", step(32.0))
    }

    @Test
    fun `R097 relative strength uses lean mass when it is known`() {
        val bench = CATALOG.getValue("bench_press")
        val lift = set(bench, weightKg = 100.0, reps = 5)
        fun index(fat: Double?) = StrengthIndex
            .of(lift, bench, BiologicalSex.MALE, BodyComposition.strengthScale(profile().copy(bodyFatPercent = fat)))!!
        assertTrue(index(30.0) > index(null))
        assertTrue(index(10.0) < index(null))
    }

    @Test
    fun `R098 every exercise has a tempo that suits it`() {
        fun tempo(id: String, goal: TrainingGoal = TrainingGoal.HYPERTROPHY) =
            BiometricAdapter.tempo(item(id), context(profile(goal = goal)))
        assertEquals("3-1-1-0", tempo("bench_press").toString())
        assertEquals("2-1-1-0", tempo("bench_press", TrainingGoal.STRENGTH).toString())
        assertEquals("2-0-1-1", tempo("lateral_raise").toString())
        assertNull(tempo("plank"))
    }

    @Test
    fun `R099 only heavy compounds hold the breath`() {
        fun breathing(id: String, target: SetTarget) = BiometricAdapter.breathing(item(id, target = target), context())
        assertEquals(Breathing.VALSALVA, breathing("back_squat", SetTarget(4..6, 2)))
        assertEquals(Breathing.EXHALE_ON_EFFORT, breathing("back_squat", SetTarget(8..12, 2)))
        assertEquals(Breathing.EXHALE_ON_EFFORT, breathing("dumbbell_curl", SetTarget(4..6, 2)))
        assertEquals(Breathing.STEADY, breathing("plank", SetTarget(30..60, 2)))
    }

    @Test
    fun `R100 under eighteen never less than six repetitions or two in reserve`() {
        val young = BiometricAdapter.protectYouth(item("back_squat", target = SetTarget(3..5, 0)), context(age = 16)).target
        assertEquals(SetTarget(6..8, 2), young)
        assertEquals(SetTarget(3..5, 0), BiometricAdapter.protectYouth(item("back_squat", target = SetTarget(3..5, 0)), context(age = 18)).target)
    }

    @Test
    fun `R091 no exercise rests less than a minute`() {
        val woman = context(profile(sex = BiologicalSex.FEMALE, goal = TrainingGoal.RECOMPOSITION))
        assertTrue(CATALOG.keys.all { BiometricAdapter.restSeconds(item(it), woman) in 60..240 })
    }

    @Test
    fun `R096 it also applies to who has never trained here`() {
        val heavy = context(profile().copy(bodyFatPercent = 35.0))
        assertEquals("incline_push_up", CalisthenicsLadder.step(item("push_up"), heavy).exercise.id)
        assertEquals("assisted_pull_up", CalisthenicsLadder.step(item("pull_up"), heavy).exercise.id)
        assertEquals("push_up", CalisthenicsLadder.step(item("push_up"), context()).exercise.id)
    }
}
