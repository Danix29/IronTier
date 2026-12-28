package io.github.danix29.irontier.domain.checkin

import io.github.danix29.irontier.domain.NOW
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class CheckInVerifierTest {
    private val verifier = CheckInVerifier()
    private val gym = GeoPoint(40.0, -3.0)

    /** One degree of latitude is about 111.2 km. */
    private fun metersNorth(meters: Double) = GeoPoint(40.0 + meters / 111_195.0, -3.0)

    private fun fix(
        point: GeoPoint = gym,
        accuracy: Double = 10.0,
        at: Instant = NOW,
        mock: Boolean = false,
    ) = LocationFix(point, accuracy, at, mock)

    @Test
    fun `measures great-circle distances`() {
        assertEquals(0.0, gym.distanceMetersTo(gym))
        assertEquals(504_600.0, GeoPoint(40.4168, -3.7038).distanceMetersTo(GeoPoint(41.3874, 2.1686)), 2_000.0)
        assertEquals(20_015_087.0, GeoPoint(0.0, 0.0).distanceMetersTo(GeoPoint(0.0, 180.0)), 1_000.0)
        assertEquals(222.4, GeoPoint(0.0, 179.999).distanceMetersTo(GeoPoint(0.0, -179.999)), 0.5)
    }

    @Test
    fun `rejects impossible coordinates`() {
        assertThrows<IllegalArgumentException> { GeoPoint(90.1, 0.0) }
        assertThrows<IllegalArgumentException> { GeoPoint(0.0, -180.1) }
        assertThrows<IllegalArgumentException> { GeoPoint(Double.NaN, 0.0) }
        assertThrows<IllegalArgumentException> { fix(accuracy = -1.0) }
    }

    @Test
    fun `accepts any real location when no gym is saved`() {
        assertEquals(CheckInResult.Accepted(null), verifier.verify(fix(), usualGym = null, NOW))
    }

    @Test
    fun `accepts a location inside the gym radius`() {
        assertInstanceOf(CheckInResult.Accepted::class.java, verifier.verify(fix(metersNorth(140.0), 0.0), gym, NOW))
    }

    @Test
    fun `rejects a location outside the gym radius`() {
        val result = assertInstanceOf(CheckInResult.TooFar::class.java, verifier.verify(fix(metersNorth(500.0)), gym, NOW))

        assertEquals(500.0, result.distanceMeters, 1.0)
    }

    @Test
    fun `gives the benefit of the doubt within the reported accuracy`() {
        assertInstanceOf(CheckInResult.Accepted::class.java, verifier.verify(fix(metersNorth(200.0), 60.0), gym, NOW))
        assertInstanceOf(CheckInResult.TooFar::class.java, verifier.verify(fix(metersNorth(200.0), 40.0), gym, NOW))
    }

    @Test
    fun `rejects mock locations even without a saved gym`() {
        assertEquals(CheckInResult.MockLocation, verifier.verify(fix(mock = true), usualGym = null, NOW))
    }

    @Test
    fun `rejects locations older than two minutes`() {
        assertInstanceOf(CheckInResult.Accepted::class.java, verifier.verify(fix(at = NOW.minusSeconds(120)), gym, NOW))
        assertEquals(CheckInResult.StaleLocation, verifier.verify(fix(at = NOW.minusSeconds(121)), gym, NOW))
    }

    @Test
    fun `rejects locations dated in the future`() {
        assertEquals(CheckInResult.StaleLocation, verifier.verify(fix(at = NOW.plusSeconds(121)), gym, NOW))
    }

    @Test
    fun `rejects locations too imprecise to prove anything`() {
        assertEquals(CheckInResult.LowAccuracy, verifier.verify(fix(accuracy = 201.0), gym, NOW))
    }
}
