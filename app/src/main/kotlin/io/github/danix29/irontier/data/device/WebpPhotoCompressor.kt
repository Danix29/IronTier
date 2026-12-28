package io.github.danix29.irontier.data.device

import android.graphics.Bitmap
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
        decodeBounded(jpeg, MAX_SIDE).useThenRecycle { decoded ->
            val scale = (MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height)).coerceAtMost(1f)
            val matrix = Matrix().apply {
                postScale(scale, scale)
                postRotate(rotationDegrees.toFloat())
            }
            // The same object when there is nothing to change. Recycling it twice is harmless.
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).useThenRecycle { upright ->
                val output = ByteArrayOutputStream()
                if (!upright.compress(webp(), QUALITY, output)) throw IOException("photo could not be compressed")
                output.toByteArray()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun webp(): Bitmap.CompressFormat =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP

    companion object {
        const val MAX_SIDE = 1080
        private const val QUALITY = 75
    }
}
