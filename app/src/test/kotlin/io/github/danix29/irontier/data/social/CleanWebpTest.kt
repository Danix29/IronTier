package io.github.danix29.irontier.data.social

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class CleanWebpTest {
    private fun chunk(name: String, data: ByteArray): ByteArray =
        ByteBuffer.allocate(8 + data.size + data.size % 2).order(ByteOrder.LITTLE_ENDIAN)
            .put(name.encodeToByteArray()).putInt(data.size).put(data).array()

    private fun webp(vararg chunks: ByteArray): ByteArray {
        val body = chunks.fold(ByteArray(0)) { all, chunk -> all + chunk }
        return ByteBuffer.allocate(12 + body.size).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".encodeToByteArray()).putInt(body.size + 4).put("WEBP".encodeToByteArray()).put(body).array()
    }

    private fun extended(flags: Int) = chunk("VP8X", byteArrayOf(flags.toByte(), 0, 0, 0, 1, 0, 0, 1, 0, 0))

    private val image = chunk("VP8 ", byteArrayOf(1, 2, 3))

    @Test
    fun `profile, EXIF, XMP and unknown data are removed and the header no longer announces them`() {
        val dirty = webp(
            extended(0x20 or 0x10 or 0x08 or 0x04),
            chunk("ICCP", ByteArray(7)),
            image,
            chunk("EXIF", ByteArray(20)),
            chunk("XMP ", ByteArray(5)),
            chunk("SMSG", ByteArray(3)),
        )

        assertArrayEquals(webp(extended(0x10), image), cleanWebp(dirty))
    }

    @Test
    fun `a clean image does not change`() {
        assertArrayEquals(webp(image), cleanWebp(webp(image)))
    }

    @Test
    fun `anything that is not a whole WebP is refused`() {
        listOf(ByteArray(0), ByteArray(40), webp(image).copyOf(18), webp(chunk("VP8 ", ByteArray(4)).also { it[7] = -1 }),
            webp(chunk("VP8X", ByteArray(0)), image), webp(chunk("VP8X", ByteArray(12)), image), webp(chunk("VP8X", ByteArray(0))))
            .forEach { assertThrows(IOException::class.java) { cleanWebp(it) } }
    }
}
