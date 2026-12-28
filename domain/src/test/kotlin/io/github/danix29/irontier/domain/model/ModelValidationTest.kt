package io.github.danix29.irontier.domain.model

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.NOW
import io.github.danix29.irontier.domain.checkin.CheckIn
import io.github.danix29.irontier.domain.checkin.GeoPoint
import io.github.danix29.irontier.domain.profile
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import io.github.danix29.irontier.domain.set
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class ModelValidationTest {
    @ParameterizedTest
    @ValueSource(doubles = [29.9, 300.1, 0.0, -80.0, Double.NaN, Double.POSITIVE_INFINITY])
    fun `profile rejects impossible body weights`(weight: Double) {
        assertThrows<IllegalArgumentException> { profile(weightKg = weight) }
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 7])
    fun `profile rejects unsupported training frequencies`(days: Int) {
        assertThrows<IllegalArgumentException> { profile(trainingDaysPerWeek = days) }
    }

    @Test
    fun `profile accepts its range limits`() {
        assertDoesNotThrow { profile(weightKg = 30.0, heightCm = 120.0, trainingDaysPerWeek = 2) }
        assertDoesNotThrow { profile(weightKg = 300.0, heightCm = 230.0, trainingDaysPerWeek = 6) }
    }

    @Test
    fun `a set needs repetitions or a duration`() {
        assertThrows<IllegalArgumentException> { set(weightKg = 100.0, reps = 0, seconds = 0) }
    }

    @ParameterizedTest
    @CsvSource("-1.0, 5, 0", "NaN, 5, 0", "1000.5, 5, 0", "50.0, -1, 0", "50.0, 5, -1", "50.0, 5, 11")
    fun `a set rejects impossible values`(weight: Double, reps: Int, rir: Int) {
        assertThrows<IllegalArgumentException> { set(weightKg = weight, reps = reps, rir = rir) }
    }

    @ParameterizedTest
    @CsvSource("0, true", "4, true", "5, false", "10, false")
    fun `only sets within four repetitions of failure are effective`(rir: Int, effective: Boolean) {
        assertEquals(effective, set(weightKg = 50.0, reps = 5, rir = rir).isEffective)
    }

    @Test
    fun `an exercise needs a primary muscle`() {
        assertThrows<IllegalArgumentException> { BENCH.copy(stimulus = emptyMap()) }
        assertThrows<IllegalArgumentException> { BENCH.copy(stimulus = mapOf(MuscleGroup.CHEST to 0.5)) }
        assertThrows<IllegalArgumentException> { BENCH.copy(stimulus = mapOf(MuscleGroup.CHEST to 1.5)) }
    }

    @Test
    fun `primary muscles exclude secondary ones`() {
        assertEquals(setOf(MuscleGroup.CHEST), BENCH.primaryMuscles)
    }

    @Test
    fun `a session cannot end before it starts`() {
        assertThrows<IllegalArgumentException> { WorkoutSession(1, startedAt = NOW, endedAt = NOW.minusSeconds(1)) }
        assertDoesNotThrow { WorkoutSession(1, startedAt = NOW, endedAt = NOW) }
    }

    @ParameterizedTest
    @ValueSource(strings = ["../secret.webp", "a/b.webp", "a\\b.webp", "photo.jpg", ".webp", "", "photo.webp/.."])
    fun `check-in photos cannot point outside their folder`(name: String) {
        assertThrows<IllegalArgumentException> { CheckIn(GeoPoint(40.0, -3.0), 10.0, NOW, name) }
    }

    @Test
    fun `routines reject impossible values`() {
        val exercise = RoutineExercise("bench", sets = 3, target = SetTarget(6..10, 2), restSeconds = 120)

        assertThrows<IllegalArgumentException> { Routine(" ", listOf(exercise)) }
        assertThrows<IllegalArgumentException> { Routine("a".repeat(81), listOf(exercise)) }
        assertThrows<IllegalArgumentException> { exercise.copy(sets = 0) }
        assertThrows<IllegalArgumentException> { exercise.copy(restSeconds = -1) }
    }

    @Test
    fun `duplicating a routine creates an unsaved copy`() {
        val exercise = RoutineExercise("bench", sets = 3, target = SetTarget(6..10, 2), restSeconds = 120)
        val original = Routine("Torso", listOf(exercise), id = 7)

        assertEquals(Routine("Torso (copia)", listOf(exercise), Routine.NEW_ID), original.duplicate("Torso (copia)"))
    }
}
