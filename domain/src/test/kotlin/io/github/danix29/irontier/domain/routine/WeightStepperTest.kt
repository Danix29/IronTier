package io.github.danix29.irontier.domain.routine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class WeightStepperTest {
    @ParameterizedTest
    @CsvSource("0, 1", "7, 8", "19, 20", "20, 22.5", "21, 22.5", "80, 82.5", "81.25, 82.5", "1000, 1000")
    fun `up moves to the next loadable weight`(from: Double, to: Double) {
        assertEquals(to, WeightStepper.up(from))
    }

    @ParameterizedTest
    @CsvSource("0, 0", "1, 0", "0.5, 0", "20, 19", "22.5, 20", "21, 20", "82.5, 80", "81.25, 80")
    fun `down moves to the previous loadable weight`(from: Double, to: Double) {
        assertEquals(to, WeightStepper.down(from))
    }
}
