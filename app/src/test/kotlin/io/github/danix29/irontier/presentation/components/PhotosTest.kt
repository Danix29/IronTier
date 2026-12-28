package io.github.danix29.irontier.presentation.components

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotosTest {
    private val photos = PhotoLoader()

    private fun webp(width: Int, height: Int): ByteArray = ByteArrayOutputStream().also {
        @Suppress("DEPRECATION")
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.WEBP, 80, it)
    }.toByteArray()

    @Test
    fun `a photo keeps its size, and a huge one from a friend does not fill the memory`() = runTest {
        assertEquals(810 to 1080, photos.load(webp(810, 1080))!!.let { it.width to it.height })

        val huge = photos.load(webp(6_000, 4_000))!!

        assertTrue("${huge.width}x${huge.height}", huge.width < 2 * PhotoLoader.MAX_SIDE)
    }

    @Test
    fun `a photo already seen is not decoded again`() = runTest {
        val file = File.createTempFile("photo", ".webp").apply { writeBytes(webp(300, 200)) }
        val first = photos.load(file)

        assertNotNull(first)
        assertSame(first, photos.load(File(file.path)))
        assertSame(first, photos.inMemory(file))
    }

    @Test
    fun `a missing or damaged photo is not an error`() = runTest {
        assertNull(photos.load(File("missing.webp")))
        assertNull(photos.load(byteArrayOf(1, 2, 3)))
    }
}
