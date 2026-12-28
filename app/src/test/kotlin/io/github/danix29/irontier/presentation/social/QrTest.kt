package io.github.danix29.irontier.presentation.social

import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.RoomCode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class QrTest {
    /** The code as a camera sees it: gray, with margins and rows longer than the image. */
    private fun photograph(text: String, scale: Int = 6): Triple<ByteArray, Int, Int> {
        val matrix = qrMatrix(text)
        val side = matrix.width * scale
        val stride = side + 32
        val pixels = ByteArray(stride * side) { index ->
            val x = index % stride
            val y = index / stride
            (if (x < side && matrix.get(x / scale, y / scale)) 40 else 210).toByte()
        }
        return Triple(pixels, stride, side)
    }

    private fun read(text: String): String? = photograph(text).let { (pixels, stride, side) -> readQr(pixels, stride, side, side) }

    @Test
    fun `a friend's code survives the trip through the camera`() {
        val code = FriendCode("IRON-7K9P")
        assertEquals(code, FriendCode.parse(read(code.link)!!))
    }

    @Test
    fun `a room code is not taken for a friend`() {
        val code = RoomCode("ABC234")
        val text = read(code.link)!!
        assertEquals(code, RoomCode.parse(text))
        assertNull(FriendCode.parse(text))
    }

    @Test
    fun `an image without a code gives nothing`() {
        assertNull(readQr(ByteArray(100 * 100) { (it % 251).toByte() }, 100, 100, 100))
    }

    @Test
    fun `a frame that makes no sense is skipped instead of closing the app`() {
        assertNull(readQr(ByteArray(10), 100, 100, 100))
        assertNull(readQr(ByteArray(0), 0, 0, 0))
        assertNull(readQr(ByteArray(100), 10, 20, 10))
        assertNull(readQr(ByteArray(100), 10, -1, 10))
    }
}
