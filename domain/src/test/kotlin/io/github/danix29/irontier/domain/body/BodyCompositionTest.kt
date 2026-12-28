package io.github.danix29.irontier.domain.body

import io.github.danix29.irontier.domain.TODAY
import io.github.danix29.irontier.domain.model.BiologicalSex.FEMALE
import io.github.danix29.irontier.domain.model.BiologicalSex.MALE
import io.github.danix29.irontier.domain.nutrition.BmrFormula
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.profile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class BodyCompositionTest {
    @Test
    fun `the US Navy formula matches its published equations`() {
        // 495 / (1.0324 - 0.19077 log10(85 - 38) + 0.15456 log10(180)) - 450
        assertEquals(16.1, BodyFatEstimator.navy(MALE, 180.0, BodyMeasurements(neckCm = 38.0, waistCm = 85.0))!!, 0.1)
        // 495 / (1.29579 - 0.35004 log10(72 + 96 - 32) + 0.22100 log10(165)) - 450
        assertEquals(26.4, BodyFatEstimator.navy(FEMALE, 165.0, BodyMeasurements(32.0, 72.0, 96.0))!!, 0.1)
    }

    @Test
    fun `women need the hip and nobody can have a neck wider than the waist`() {
        assertNull(BodyFatEstimator.navy(FEMALE, 165.0, BodyMeasurements(32.0, 72.0)))
        assertNull(BodyFatEstimator.navy(MALE, 180.0, BodyMeasurements(60.0, 55.0)))
    }

    @Test
    fun `a measured value wins over the tape`() {
        val both = profile().copy(bodyFatPercent = 12.0, measurements = BodyMeasurements(38.0, 95.0))
        val composition = BodyComposition.of(both)!!
        assertEquals(12.0, composition.bodyFatPercent)
        assertEquals(BodyFatSource.MEASURED, composition.source)
        assertEquals(BodyFatSource.NAVY, BodyComposition.of(both.copy(bodyFatPercent = null))!!.source)
        assertNull(BodyComposition.of(profile()))
    }

    @Test
    fun `lean mass and FFMI follow from the body fat`() {
        val composition = BodyComposition.of(profile(weightKg = 80.0, heightCm = 180.0).copy(bodyFatPercent = 15.0))!!
        assertEquals(68.0, composition.leanMassKg, 1e-9)
        assertEquals(12.0, composition.fatMassKg, 1e-9)
        assertEquals(20.99, composition.ffmi, 0.01)
        assertEquals(composition.ffmi, composition.normalizedFfmi, 1e-9)
    }

    @Test
    fun `impossible measurements are rejected`() {
        assertThrows<IllegalArgumentException> { BodyMeasurements(neckCm = 5.0, waistCm = 80.0) }
        assertThrows<IllegalArgumentException> { profile().copy(bodyFatPercent = 90.0) }
    }

    @Test
    fun `energy uses lean mass when it is reliable and body weight otherwise`() {
        val calculator = NutritionCalculator()
        val lean = calculator.calculate(profile(weightKg = 80.0).copy(bodyFatPercent = 15.0), TODAY)
        assertEquals(BmrFormula.KATCH_MCARDLE, lean.formula)
        assertEquals(1839, lean.bmrKcal) // 370 + 21.6 x 68
        assertEquals(BmrFormula.MIFFLIN_ST_JEOR, calculator.calculate(profile(), TODAY).formula)
        val implausible = profile().copy(bodyFatPercent = 58.0)
        assertEquals(BmrFormula.MIFFLIN_ST_JEOR, calculator.calculate(implausible, TODAY).formula)
    }

    @Test
    fun `protein follows lean mass, so extra fat does not raise it`() {
        val calculator = NutritionCalculator()
        val lean = calculator.calculate(profile(weightKg = 80.0).copy(bodyFatPercent = 15.0), TODAY)
        val heavy = calculator.calculate(profile(weightKg = 97.0).copy(bodyFatPercent = 29.9), TODAY)
        assertTrue(heavy.protein.max - lean.protein.max in -2..2)
    }

    @Test
    fun `strength is compared with the weight a healthy body with that muscle would have`() {
        assertEquals(1.0, BodyComposition.strengthScale(profile()))
        assertTrue(BodyComposition.strengthScale(profile().copy(bodyFatPercent = 10.0)) > 1.0)
        assertEquals(0.8, BodyComposition.strengthScale(profile().copy(bodyFatPercent = 55.0)))
        assertNotNull(BodyComposition.of(profile().copy(bodyFatPercent = 55.0)))
    }
}
