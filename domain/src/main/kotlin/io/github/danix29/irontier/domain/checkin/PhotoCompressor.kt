package io.github.danix29.irontier.domain.checkin

interface PhotoCompressor {
    /** Turns a camera JPEG into a small upright WebP without metadata. */
    suspend fun compress(jpeg: ByteArray, rotationDegrees: Int): ByteArray
}
