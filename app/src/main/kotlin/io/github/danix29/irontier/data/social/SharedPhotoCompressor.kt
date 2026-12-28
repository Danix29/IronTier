package io.github.danix29.irontier.data.social

import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.scale
import io.github.danix29.irontier.data.device.decodeBounded
import io.github.danix29.irontier.data.device.useThenRecycle
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns a stored check-in photo into the small copy that friends may download. */
internal class SharedPhotoCompressor @Inject constructor() {
    suspend fun compress(photo: ByteArray): ByteArray = withContext(Dispatchers.Default) {
        decodeBounded(photo, MAX_SIDE).useThenRecycle { original ->
            for (side in SIDES) original.reduce(side)?.let { return@withContext it }
        }
        throw IOException("photo could not be reduced enough")
    }

    /** Null when it is still too large with the lowest quality. */
    private fun Bitmap.reduce(side: Int): ByteArray? {
        val factor = (side.toFloat() / maxOf(width, height)).coerceAtMost(1f)
        fun reduced(length: Int) = (length * factor).roundToInt().coerceAtLeast(1)
        val small = scale(reduced(width), reduced(height))
        try {
            return QUALITIES.firstNotNullOfOrNull { quality -> cleanWebp(small.toWebp(quality)).takeIf { it.size <= MAX_BYTES } }
        } finally {
            if (small !== this) small.recycle() // It is the same one when it was already small.
        }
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
