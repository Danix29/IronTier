package io.github.danix29.irontier.data.social

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val HEADER_BYTES = 12
private const val CHUNK_HEADER_BYTES = 8
private const val EXTENDED = "VP8X"
private const val EXTENDED_BYTES = 10

/** ICC profile, EXIF and XMP bits of the extended header. */
private const val METADATA_FLAGS = 0x20 or 0x08 or 0x04
private const val LOSSY = "VP8 "
private const val LOSSLESS = "VP8L"
private val IMAGE_CHUNKS = setOf(EXTENDED, LOSSY, LOSSLESS, "ALPH")

/** The same image without anything else: color profile, EXIF, XMP and whatever a manufacturer may add. */
internal fun cleanWebp(webp: ByteArray): ByteArray {
    val input = ByteBuffer.wrap(webp).order(ByteOrder.LITTLE_ENDIAN)
    if (webp.size < HEADER_BYTES || webp.text(0) != "RIFF" || webp.text(8) != "WEBP") throw IOException("not a WebP")

    val chunks = ByteArrayOutputStream()
    var offset = HEADER_BYTES
    var hasImage = false
    while (offset + CHUNK_HEADER_BYTES <= webp.size) {
        val name = webp.text(offset)
        val size = input.getInt(offset + 4)
        val end = offset.toLong() + CHUNK_HEADER_BYTES + size + size % 2
        if (size < 0 || end > webp.size) throw IOException("truncated WebP")
        if (name == EXTENDED && size != EXTENDED_BYTES) throw IOException("invalid VP8X")
        if (name in IMAGE_CHUNKS) {
            val chunk = webp.copyOfRange(offset, end.toInt())
            if (name == EXTENDED) {
                chunk[CHUNK_HEADER_BYTES] = (chunk[CHUNK_HEADER_BYTES].toInt() and METADATA_FLAGS.inv()).toByte()
            }
            chunks.write(chunk)
            hasImage = hasImage || name == LOSSY || name == LOSSLESS
        }
        offset = end.toInt()
    }
    if (offset != webp.size || !hasImage) throw IOException("truncated WebP")
    val header = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".encodeToByteArray())
        .putInt(chunks.size() + 4)
        .put("WEBP".encodeToByteArray())
    return header.array() + chunks.toByteArray()
}

private fun ByteArray.text(offset: Int): String = decodeToString(offset, offset + 4)
