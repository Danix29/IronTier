package io.github.danix29.irontier.domain.checkin

import java.time.Instant

/** @property photoFileName bare name inside the app's private photo folder, never a path. */
data class CheckIn(
    val point: GeoPoint,
    val accuracyMeters: Double,
    val capturedAt: Instant,
    val photoFileName: String,
    val id: Long = NEW_ID,
) {
    init {
        require(accuracyMeters >= 0.0 && accuracyMeters.isFinite()) { "invalid accuracy: $accuracyMeters" }
        // Backups can bring names from outside, so anything that could escape the folder is rejected.
        require(SAFE_FILE_NAME.matches(photoFileName)) { "unsafe photo file name" }
    }

    companion object {
        const val NEW_ID = 0L
        private val SAFE_FILE_NAME = Regex("[A-Za-z0-9_-]{1,100}\\.webp")
    }
}
