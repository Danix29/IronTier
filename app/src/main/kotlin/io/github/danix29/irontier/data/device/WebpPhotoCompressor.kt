package io.github.danix29.irontier.data.device

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import io.github.danix29.irontier.domain.checkin.PhotoCompressor
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class WebpPhotoCompressor @Inject constructor() : PhotoCompressor {
    override suspend fun compress(jpeg: ByteArray, rotationDegrees: Int): ByteArray = withContext(Dispatchers.Default) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        // Halving while decoding keeps a 12 MP photo from taking 48 MB of memory.
        val options = BitmapFactory.Options().apply { inSampleSize = Integer.highestOneBit((longSide / MAX_SIDE).coerceAtLeast(1)) }
        val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, options) ?: throw IOException("unreadable photo")

        val scale = (MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotationDegrees.toFloat())
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        val output = ByteArrayOutputStream()
        val written = upright.compress(webp(), QUALITY, output)
        if (upright !== decoded) upright.recycle()
        decoded.recycle()
        if (!written) throw IOException("photo could not be compressed")
        output.toByteArray()
    }

    @Suppress("DEPRECATION")
    private fun webp(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    companion object {
        const val MAX_SIDE = 1080
        private const val QUALITY = 75
    }
}
