package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.catalog.MovementPattern
import io.github.danix29.irontier.domain.gym.GymCatalog
import io.github.danix29.irontier.domain.gym.Station
import io.github.danix29.irontier.domain.routine.SetTarget
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JointGuardTest {
    private fun hurting(vararg joints: Joint, gym: Boolean = true) = context(
        settings = CoachSettings(discomfort = joints.toSet()),
        gym = if (gym) GymCatalog.BASIC_FIT_HILADOS else GymCatalog.BASIC_FIT_HILADOS.copy(stations = mapOf(Station.RACK to 1)),
    )

    @Test
    fun `R031 a sore joint replaces what loads it most`() {
        val replaced = JointGuard.protect(items("back_squat"), hurting(Joint.KNEE)).single()
        assertFalse(Joint.KNEE in replaced.traits.stressed)
        assertEquals("back_squat", replaced.replaces?.id)
        assertEquals(CATALOG.getValue("back_squat").primaryMuscles.first(), replaced.exercise.primaryMuscles.first())
    }

    @Test
    fun `R032 without a substitute it gets lighter and longer`() {
        val kept = JointGuard.protect(listOf(item("back_squat", target = SetTarget(6..10, 2))), hurting(Joint.KNEE, gym = false)).single()
        assertEquals("back_squat", kept.exercise.id)
        assertEquals(0.8, kept.loadFactor, 1e-9)
        assertEquals(10..14, kept.target.range)
    }

    @Test
    fun `R033 with a sore shoulder the overhead press changes to a friendlier push`() {
        val replaced = JointGuard.protect(items("overhead_press"), hurting(Joint.SHOULDER)).single()
        assertTrue(replaced.traits.pattern.isPush)
        assertFalse(Joint.SHOULDER in replaced.traits.stressed)
    }

    @Test
    fun `R034 the knee extension never goes under twelve repetitions`() {
        assertEquals(12..15, JointGuard.limitShear(item("leg_extension", target = SetTarget(8..12, 1))).target.range)
        assertEquals(8..12, JointGuard.limitShear(item("leg_curl", target = SetTarget(8..12, 1))).target.range)
    }

    @Test
    fun `R035 over fifty or with a sore back only one heavy spinal exercise stays`() {
        val day = items("back_squat", "romanian_deadlift", "barbell_row")
        fun axial(context: CoachContext) = JointGuard.limitAxial(day, context).count { it.traits.isAxial }
        assertEquals(3, axial(context(age = 30)))
        assertEquals(1, axial(context(age = 55)))
        assertEquals(1, axial(hurting(Joint.LOWER_BACK)))
    }

    @Test
    fun `R036 over sixty nobody holds their breath`() {
        val heavy = item("deadlift", target = SetTarget(3..5, 2))
        assertEquals(Breathing.VALSALVA, BiometricAdapter.breathing(heavy, context(age = 30)))
        assertEquals(Breathing.EXHALE_ON_EFFORT, BiometricAdapter.breathing(heavy, context(age = 61)))
    }

    @Test
    fun `R037 a sore elbow slows the lowering of arm work`() {
        val curl = item("dumbbell_curl").copy(tempo = Tempo(2, 0, 1, 1))
        assertEquals(4, JointGuard.protectTendon(curl, hurting(Joint.ELBOW)).tempo!!.eccentric)
        assertEquals(2, JointGuard.protectTendon(curl, hurting(Joint.KNEE)).tempo!!.eccentric)
    }

    @Test
    fun `R038 two pushes add rear shoulder work to the warm-up`() {
        fun drills(vararg ids: String) = WarmUpDesigner.design(items(*ids), context()).drills.map { it.id }
        assertTrue("band_pull_apart" in drills("bench_press", "overhead_press"))
        assertFalse("band_pull_apart" in drills("back_squat"))
    }

    @Test
    fun `R039 weight never rises more than ten percent at once`() {
        assertEquals(66.0, JointGuard.capIncrease(lastKg = 60.0, proposedKg = 80.0), 1e-9)
        assertEquals(62.5, JointGuard.capIncrease(lastKg = 60.0, proposedKg = 62.5), 1e-9)
    }

    @Test
    fun `R040 a sudden rise in volume removes one set per exercise`() {
        val calm = (0..3).flatMap { week -> session("bench_press", week * 7 + 2, 60.0, sets = 6) }
        val spike = calm + session("bench_press", 1, 60.0, sets = 12)
        assertEquals(listOf(2, 2), JointGuard.limitSpike(listOf(item("bench_press", 3), item("cable_fly", 2)), context(history = spike)).map { it.sets })
        assertEquals(3, JointGuard.limitSpike(items("bench_press"), context(history = calm)).single().sets)
        assertEquals(MovementPattern.HORIZONTAL_PUSH, ExerciseTraits.of(CATALOG.getValue("bench_press")).pattern)
    }
}
