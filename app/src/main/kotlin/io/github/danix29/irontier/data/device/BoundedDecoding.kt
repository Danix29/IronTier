package io.github.danix29.irontier.data.device

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.IOException

/**
 * At least as large as [maxSide] asks for, but halved while decoding as many times as possible: a 12 MP photo would
 * take 48 MB of memory otherwise.
 */
internal fun decodeBounded(photo: ByteArray, maxSide: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(photo, 0, photo.size, bounds)
    val sample = Integer.highestOneBit((maxOf(bounds.outWidth, bounds.outHeight) / maxSide).coerceAtLeast(1))
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(photo, 0, photo.size, options) ?: throw IOException("unreadable photo")
}

/** Frees the pixels at once, without waiting for the garbage collector, whatever happens in between. */
internal inline fun <T> Bitmap.useThenRecycle(action: (Bitmap) -> T): T = try {
    action(this)
} finally {
    recycle()
}
