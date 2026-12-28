package io.github.danix29.irontier.presentation.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes off the main thread, and keeps the last ones in memory so that scrolling back shows them at once. */
internal class PhotoLoader {
    private val cache = object : LruCache<Any, ImageBitmap>(MAX_BYTES) {
        override fun sizeOf(key: Any, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    }

    fun clear() = cache.evictAll()

    fun inMemory(source: Any): ImageBitmap? = cache[source]

    /** Null when it is missing or damaged. */
    suspend fun load(file: File): ImageBitmap? = load(file) { BitmapFactory.decodeFile(file.path, it) }

    /** The array itself is the key: the same photo is always the same object. */
    suspend fun load(webp: ByteArray): ImageBitmap? = load(webp) { BitmapFactory.decodeByteArray(webp, 0, webp.size, it) }

    private suspend fun load(source: Any, decode: (BitmapFactory.Options) -> Bitmap?): ImageBitmap? =
        cache[source] ?: withContext(Dispatchers.IO) {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            decode(bounds)
            // A few kilobytes can hide thousands of pixels per side, and the photos of others are not under our control.
            val sample = Integer.highestOneBit((maxOf(bounds.outWidth, bounds.outHeight) / MAX_SIDE).coerceAtLeast(1))
            decode(BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()?.also { cache.put(source, it) }
        }

    companion object {
        /** Longest side of the photos of the app: it never loses detail. */
        const val MAX_SIDE = 1080

        /** Some nine photos. */
        private const val MAX_BYTES = 32 * 1024 * 1024
    }
}

private val loader = PhotoLoader()

/** When the data or the account they belong to are gone. */
internal fun forgetPhotos() = loader.clear()

/** @property image null when the photo is missing or damaged. */
class LoadedPhoto(val image: ImageBitmap?)

/** Null while it loads. */
@Composable
fun rememberPhoto(file: File): LoadedPhoto? = rememberPhoto(file) { loader.load(file) }

/** Null while it loads. */
@Composable
fun rememberPhoto(webp: ByteArray): LoadedPhoto? = rememberPhoto(webp) { loader.load(webp) }

@Composable
private fun rememberPhoto(source: Any, load: suspend () -> ImageBitmap?): LoadedPhoto? {
    var photo by remember(source) { mutableStateOf(loader.inMemory(source)?.let(::LoadedPhoto)) }
    LaunchedEffect(source) { if (photo == null) photo = LoadedPhoto(load()) }
    return photo
}
