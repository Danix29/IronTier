package io.github.danix29.irontier.domain.checkin

import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class GeoPoint(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "latitude out of range: $latitude" }
        require(longitude in -180.0..180.0) { "longitude out of range: $longitude" }
    }

    /** Great-circle distance (haversine). */
    fun distanceMetersTo(other: GeoPoint): Double {
        val lat1 = latitude * RADIANS
        val lat2 = other.latitude * RADIANS
        val halfLat = sin((lat2 - lat1) / 2)
        val halfLon = sin((other.longitude - longitude) * RADIANS / 2)
        val a = halfLat * halfLat + cos(lat1) * cos(lat2) * halfLon * halfLon
        return 2 * EARTH_RADIUS_METERS * asin(sqrt(a.coerceAtMost(1.0)))
    }

    private companion object {
        const val EARTH_RADIUS_METERS = 6_371_008.8
        const val RADIANS = PI / 180
    }
}

data class LocationFix(
    val point: GeoPoint,
    val accuracyMeters: Double,
    val capturedAt: Instant,
    val isMock: Boolean,
) {
    init {
        require(accuracyMeters >= 0.0 && accuracyMeters.isFinite()) { "invalid accuracy: $accuracyMeters" }
    }
}

sealed interface CheckInResult {
    /** @property distanceMeters null when the user has not saved a usual gym. */
    data class Accepted(val distanceMeters: Double?) : CheckInResult
    data class TooFar(val distanceMeters: Double) : CheckInResult
    data object MockLocation : CheckInResult
    data object StaleLocation : CheckInResult
    data object LowAccuracy : CheckInResult
}

/** Decides whether a single location fix proves attendance. The distance is reduced by the fix's own accuracy. */
class CheckInVerifier(
    private val radiusMeters: Double = 150.0,
    private val maxAccuracyMeters: Double = 200.0,
    private val maxAge: Duration = Duration.ofMinutes(2),
) {
    fun verify(fix: LocationFix, usualGym: GeoPoint?, now: Instant): CheckInResult {
        val distance = usualGym?.distanceMetersTo(fix.point)
        return when {
            fix.isMock -> CheckInResult.MockLocation
            Duration.between(fix.capturedAt, now).abs() > maxAge -> CheckInResult.StaleLocation
            fix.accuracyMeters > maxAccuracyMeters -> CheckInResult.LowAccuracy
            distance != null && distance - fix.accuracyMeters > radiusMeters -> CheckInResult.TooFar(distance)
            else -> CheckInResult.Accepted(distance)
        }
    }
}
