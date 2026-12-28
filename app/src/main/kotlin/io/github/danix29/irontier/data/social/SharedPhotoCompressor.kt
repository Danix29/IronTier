package io.github.danix29.irontier.data.social

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.graphics.scale
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns a stored check-in photo into the small copy that friends may download. */
internal class SharedPhotoCompressor @Inject constructor() {
    suspend fun compress(photo: ByteArray): ByteArray = withContext(Dispatchers.Default) {
        val original = BitmapFactory.decodeByteArray(photo, 0, photo.size) ?: throw IOException("unreadable photo")
        for (side in SIDES) {
            val factor = (side.toFloat() / maxOf(original.width, original.height)).coerceAtMost(1f)
            val small = original.scale((original.width * factor).roundToInt(), (original.height * factor).roundToInt())
            for (quality in QUALITIES) {
                val webp = cleanWebp(small.toWebp(quality))
                if (webp.size <= MAX_BYTES) return@withContext webp
            }
        }
        throw IOException("photo could not be reduced enough")
    }

    private fun Bitmap.toWebp(quality: Int): ByteArray {
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        val output = ByteArrayOutputStream()
        if (!compress(format, quality, output)) throw IOException("photo could not be compressed")
        return output.toByteArray()
    }

    companion object {
        const val MAX_BYTES = 60 * 1024
        const val MAX_SIDE = 600
        private val SIDES = listOf(MAX_SIDE, 450, 300)
        private val QUALITIES = listOf(70, 50, 30)
    }
}
