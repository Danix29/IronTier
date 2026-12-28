package io.github.danix29.irontier.data.social

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SharedPhotoCompressorTest {
    private val compressor = SharedPhotoCompressor()

    /** Noise is the worst case for any compressor. */
    private fun noise(width: Int, height: Int): ByteArray {
        val random = Random(1)
        val bitmap = Bitmap.createBitmap(IntArray(width * height) { random.nextInt() or (0xFF shl 24) }, width, height, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    @Test
    fun `even the worst photo fits in 60 KB, without metadata`() = runTest {
        val webp = compressor.compress(noise(1080, 810))

        assertTrue("${webp.size} bytes", webp.size <= SharedPhotoCompressor.MAX_BYTES)
        assertArrayEquals(webp, cleanWebp(webp))
        val photo = BitmapFactory.decodeByteArray(webp, 0, webp.size)
        assertTrue(maxOf(photo.width, photo.height) <= SharedPhotoCompressor.MAX_SIDE)
        assertEquals(4f / 3, photo.width.toFloat() / photo.height, 0.02f)
    }

    private fun plain(width: Int, height: Int) = ByteArrayOutputStream().also {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
    }.toByteArray()

    @Test
    fun `an extreme shape keeps at least one pixel`() = runTest {
        for (photo in listOf(plain(1_400, 1), plain(1, 1_400), plain(1_080, 1))) {
            val webp = compressor.compress(photo)
            val small = BitmapFactory.decodeByteArray(webp, 0, webp.size)
            assertEquals(1, minOf(small.width, small.height))
        }
    }

    @Test
    fun `an ordinary photo keeps the whole 600 pixels and a small one is not enlarged`() = runTest {
        val sizes = listOf(plain(810, 1080), plain(300, 200)).map { compressor.compress(it) }
            .map { BitmapFactory.decodeByteArray(it, 0, it.size) }.map { it.width to it.height }

        assertEquals(listOf(450 to 600, 300 to 200), sizes)
    }

    @Test
    fun `an unreadable file is an error, not a crash`() = runTest {
        assertTrue(runCatching { compressor.compress(byteArrayOf(1, 2, 3)) }.exceptionOrNull() is IOException)
    }
}
