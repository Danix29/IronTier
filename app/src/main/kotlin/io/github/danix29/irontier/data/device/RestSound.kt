package io.github.danix29.irontier.data.device

import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Returns once the sound has been heard, which keeps the process awake until then. */
internal fun interface RestSound {
    suspend fun play()
}

/** The user's own notification sound, with notification usage, so silent mode is respected. */
internal class NotificationSound @Inject constructor(@param:ApplicationContext private val context: Context) : RestSound {
    /** Opening the sound asks other processes and reads a file. */
    override suspend fun play() = withContext(Dispatchers.IO) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return@withContext
        val ringtone = RingtoneManager.getRingtone(context, uri) ?: return@withContext
        ringtone.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        try {
            ringtone.play()
            delay(SOUND_MILLIS)
        } finally {
            ringtone.stop()
        }
    }

    private companion object {
        const val SOUND_MILLIS = 2_000L
    }
}
