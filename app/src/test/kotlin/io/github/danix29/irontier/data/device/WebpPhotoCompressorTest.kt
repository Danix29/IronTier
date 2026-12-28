package io.github.danix29.irontier.data.device

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WebpPhotoCompressorTest {
    private val compressor = WebpPhotoCompressor()

    /** Left half red, right half blue. */
    private fun jpeg(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)
        for (x in width / 2 until width) for (y in 0 until height) bitmap.setPixel(x, y, Color.BLUE)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
    }

    private suspend fun compress(width: Int, height: Int, rotation: Int): Pair<ByteArray, Bitmap> {
        val webp = compressor.compress(jpeg(width, height), rotation)
        return webp to BitmapFactory.decodeByteArray(webp, 0, webp.size)
    }

    @Test
    fun `a photo becomes an upright WebP of at most 1080 pixels`() = runTest {
        val (webp, photo) = compress(1920, 1440, rotation = 90)

        assertEquals("RIFF", webp.decodeToString(0, 4))
        assertEquals("WEBP", webp.decodeToString(8, 12))
        assertEquals(810 to 1080, photo.width to photo.height)
        assertTrue("red goes to the top", Color.red(photo.getPixel(405, 100)) > 200)
        assertTrue("blue goes to the bottom", Color.blue(photo.getPixel(405, 980)) > 200)
    }

    @Test
    fun `a small photo is not enlarged`() = runTest {
        val (_, photo) = compress(640, 480, rotation = 0)

        assertEquals(640 to 480, photo.width to photo.height)
    }

    @Test
    fun `unreadable data is an error, not a crash`() = runTest {
        assertTrue(runCatching { compressor.compress(byteArrayOf(1, 2, 3), 0) }.exceptionOrNull() is IOException)
    }
}
