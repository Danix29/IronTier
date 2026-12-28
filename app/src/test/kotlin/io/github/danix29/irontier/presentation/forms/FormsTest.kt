package io.github.danix29.irontier.presentation.forms

import io.github.danix29.irontier.data.CUSTOM_EXERCISE
import io.github.danix29.irontier.data.PROFILE
import io.github.danix29.irontier.data.routineExercise
import io.github.danix29.irontier.domain.body.BodyFatSource
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.catalog.ExerciseCatalog
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.toDecimalOrNull
import io.github.danix29.irontier.presentation.exercises.ExerciseForm
import io.github.danix29.irontier.presentation.exercises.filterExercises
import io.github.danix29.irontier.presentation.profile.BodyFatInput
import io.github.danix29.irontier.presentation.profile.ProfileForm
import io.github.danix29.irontier.presentation.routines.RoutineForm
import io.github.danix29.irontier.presentation.routines.withMax
import io.github.danix29.irontier.presentation.routines.withMin
import java.time.Duration
import java.time.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FormsTest {
    private val today = LocalDate.of(2026, 12, 28)

    @Test
    fun `a profile survives the round trip through its form`() {
        assertEquals(PROFILE, ProfileForm.of(PROFILE).toProfile(today))
    }

    @Test
    fun `an incomplete or impossible profile cannot be saved`() {
        val valid = ProfileForm.of(PROFILE)
        listOf(
            ProfileForm(),
            valid.copy(sex = null),
            valid.copy(day = "31", month = "2"),
            valid.copy(year = "2020"),
            valid.copy(year = "2030"),
            valid.copy(year = ""),
            valid.copy(weight = "12"),
            valid.copy(weight = "7.5.1"),
            valid.copy(height = "1.75"),
        ).forEach { assertNull(it.toProfile(today), it.toString()) }
    }

    @Test
    fun `body fat is optional, but what is chosen has to be complete`() {
        val valid = ProfileForm.of(PROFILE)
        assertNull(valid.copy(bodyFatInput = BodyFatInput.KNOWN).toProfile(today))
        assertNull(valid.copy(bodyFatInput = BodyFatInput.KNOWN, bodyFat = "80").toProfile(today))
        assertEquals(15.5, valid.copy(bodyFatInput = BodyFatInput.KNOWN, bodyFat = "15,5").toProfile(today)?.bodyFatPercent)
        assertNull(valid.copy(bodyFatInput = BodyFatInput.TAPE, neck = "38").toProfile(today))
        // What was typed in the other option does not count.
        assertNull(valid.copy(bodyFat = "15").toProfile(today)?.bodyFatPercent)
    }

    @Test
    fun `the tape needs the hip only for women`() {
        val tape = ProfileForm.of(PROFILE).copy(bodyFatInput = BodyFatInput.TAPE, neck = "38", waist = "85")
        val man = tape.copy(sex = BiologicalSex.MALE)
        assertEquals(BodyMeasurements(38.0, 85.0), man.toProfile(today)?.measurements)
        assertEquals(BodyFatSource.NAVY, man.composition(today)?.source)
        val woman = tape.copy(sex = BiologicalSex.FEMALE)
        assertNull(woman.toProfile(today))
        assertEquals(98.0, woman.copy(hip = "98").toProfile(today)?.measurements?.hipCm)
    }

    @Test
    fun `a man whose waist is not wider than the neck has measured something wrong`() {
        val man = ProfileForm.of(PROFILE).copy(sex = BiologicalSex.MALE, bodyFatInput = BodyFatInput.TAPE, neck = "45", waist = "45")
        assertNull(man.toProfile(today))
        assertEquals(BodyMeasurements(45.0, 46.0), man.copy(waist = "46").toProfile(today)?.measurements)
    }

    @Test
    fun `body composition survives the round trip`() {
        listOf(
            PROFILE.copy(bodyFatPercent = 15.5),
            PROFILE.copy(sex = BiologicalSex.FEMALE, measurements = BodyMeasurements(32.0, 70.0, 98.0)),
        ).forEach { assertEquals(it, ProfileForm.of(it).toProfile(today)) }
    }

    @Test
    fun `an unfinished date is not an error yet`() {
        assertFalse(ProfileForm(year = "2000").isBirthDateWritten)
        assertFalse(ProfileForm(day = "31", month = "2", year = "200").isBirthDateWritten)
        assertTrue(ProfileForm(day = "31", month = "2", year = "2000").isBirthDateWritten)
    }

    @Test
    fun `decimals accept comma and point and nothing else`() {
        assertEquals(72.5, "72,5".toDecimalOrNull())
        assertEquals(72.5, " 72.5 ".toDecimalOrNull())
        listOf("", "abc", "1,2,3", "NaN", "Infinity").forEach { assertNull(it.toDecimalOrNull(), it) }
    }

    @Test
    fun `numbers are written the Spanish way`() {
        assertEquals("72,5", formatDecimal(72.5))
        assertEquals("1250", formatDecimal(1250.0))
        assertEquals("1:30", formatCountdown(Duration.ofSeconds(90)))
        assertEquals("0:01", formatCountdown(Duration.ofMillis(1)))
        assertEquals("0:00", formatCountdown(Duration.ZERO))
    }

    @Test
    fun `exercises are moved, removed and ignored out of bounds`() {
        val form = RoutineForm(0, "Torso", listOf("a", "b", "c").map(::routineExercise))
        fun RoutineForm.ids() = exercises.map { it.exerciseId }

        assertEquals(listOf("b", "a", "c"), form.move(0, 1).ids())
        assertEquals(listOf("c", "a", "b"), form.move(2, 0).ids())
        assertEquals(form, form.move(0, -1))
        assertEquals(form, form.move(2, 3))
        assertEquals(listOf("a", "c"), form.remove(1).ids())
    }

    @Test
    fun `a routine needs a name and an exercise`() {
        val exercises = listOf(routineExercise("a"))
        assertTrue(RoutineForm(0, "Torso", exercises).isValid)
        assertFalse(RoutineForm(0, "  ", exercises).isValid)
        assertFalse(RoutineForm(0, "Torso", emptyList()).isValid)
    }

    @Test
    fun `the ends of a range push each other and never go below one`() {
        val target = SetTarget(6..8, 2)
        assertEquals(9..9, target.withMin(9).range)
        assertEquals(5..5, target.withMax(5).range)
        assertEquals(1..8, target.withMin(0).range)
        assertEquals(1..1, SetTarget(1..1, 2).withMax(0).range)
    }

    @Test
    fun `a custom exercise survives the round trip through its form`() {
        assertEquals(CUSTOM_EXERCISE, ExerciseForm.of(CUSTOM_EXERCISE).toExercise { error("already has an id") })
    }

    @Test
    fun `a muscle is never primary and secondary at once`() {
        val form = ExerciseForm(name = "Curl").togglePrimary(MuscleGroup.BICEPS)
        assertTrue(form.isValid)
        val moved = form.toggleSecondary(MuscleGroup.BICEPS)
        assertEquals(emptySet<MuscleGroup>(), moved.primary)
        assertEquals(setOf(MuscleGroup.BICEPS), moved.secondary)
        assertFalse(moved.isValid)
        assertEquals(form, moved.togglePrimary(MuscleGroup.BICEPS))
    }

    @Test
    fun `search ignores accents, case and word order`() {
        val all = ExerciseCatalog.exercises
        val found = filterExercises(all, "BANCA press", null)
        assertTrue(found.any { it.id == "bench_press" })
        assertEquals(found, filterExercises(all, "  préss   bancá ", null))
        assertEquals(all.toList(), filterExercises(all.toList(), "", null))
        assertTrue(filterExercises(all, "", MuscleGroup.CALVES).all { MuscleGroup.CALVES in it.primaryMuscles })
        assertEquals(emptyList<Any>(), filterExercises(all, "zzz", null))
    }
}
