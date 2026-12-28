package io.github.danix29.irontier.domain.tier

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class OneRepMaxTest {
    @ParameterizedTest
    @CsvSource("100.0, 5, 116.667", "100.0, 10, 133.333", "60.0, 3, 66.0")
    fun `applies the Epley formula`(load: Double, reps: Int, expected: Double) {
        assertEquals(expected, OneRepMax.epley(load, reps), 0.001)
    }

    @Test
    fun `a single to failure is the max itself`() {
        assertEquals(140.0, OneRepMax.epley(140.0, reps = 1))
    }

    @Test
    fun `repetitions in reserve count as repetitions left in the tank`() {
        assertEquals(OneRepMax.epley(100.0, reps = 8), OneRepMax.epley(100.0, reps = 5, rir = 3))
    }

    @Test
    fun `high repetition sets do not inflate the estimate beyond twelve`() {
        assertEquals(OneRepMax.epley(50.0, reps = 12), OneRepMax.epley(50.0, reps = 40))
        assertEquals(OneRepMax.epley(50.0, reps = 12), OneRepMax.epley(50.0, reps = 10, rir = 10))
    }

    @Test
    fun `no load means no strength`() {
        assertEquals(0.0, OneRepMax.epley(0.0, reps = 10))
    }

    @Test
    fun `rejects invalid input`() {
        assertThrows<IllegalArgumentException> { OneRepMax.epley(100.0, reps = 0) }
        assertThrows<IllegalArgumentException> { OneRepMax.epley(100.0, reps = 5, rir = -1) }
        assertThrows<IllegalArgumentException> { OneRepMax.epley(-1.0, reps = 5) }
        assertThrows<IllegalArgumentException> { OneRepMax.epley(Double.NaN, reps = 5) }
    }
}
