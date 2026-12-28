package io.github.danix29.irontier.domain.model

import io.github.danix29.irontier.domain.BENCH
import io.github.danix29.irontier.domain.profile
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
    @ValueSource(ints = [13, 101, -1])
    fun `profile rejects unsupported ages`(age: Int) {
        assertThrows<IllegalArgumentException> { profile(ageYears = age) }
    }

    @ParameterizedTest
    @ValueSource(ints = [0, 1, 7])
    fun `profile rejects unsupported training frequencies`(days: Int) {
        assertThrows<IllegalArgumentException> { profile(trainingDaysPerWeek = days) }
    }

    @Test
    fun `profile accepts its range limits`() {
        assertDoesNotThrow { profile(ageYears = 14, weightKg = 30.0, heightCm = 120.0, trainingDaysPerWeek = 2) }
        assertDoesNotThrow { profile(ageYears = 100, weightKg = 300.0, heightCm = 230.0, trainingDaysPerWeek = 6) }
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
}
