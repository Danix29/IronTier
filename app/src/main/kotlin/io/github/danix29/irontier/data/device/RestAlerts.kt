package io.github.danix29.irontier.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.MainActivity
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.repository.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Tells the user that the rest is over. The channel is silent: sound and vibration follow the app's own settings. */
@Singleton
internal class RestAlerts @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val visibility: AppVisibility,
    private val vibrations: Vibrations,
) {
    private var lastAlerted = 0L

    /** Two alarms may report the same rest when exact ones are not allowed; only the first counts. */
    suspend fun restFinished(endsAt: Long) {
        if (endsAt == lastAlerted) return
        lastAlerted = endsAt
        val current = settings.settings.first()
        if (!visibility.isVisible) notifyFinished()
        vibrations.restFinished()
        if (current.restSound) playSound()
    }

    fun dismiss() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    @SuppressLint("MissingPermission")
    private fun notifyFinished() {
        val manager = NotificationManagerCompat.from(context)
        val isAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!isAllowed) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.rest_channel), NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    setSound(null, null)
                    enableVibration(false)
                },
        )
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.rest_finished))
                .setContentText(context.getString(R.string.rest_finished_detail))
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setTimeoutAfter(NOTIFICATION_TIMEOUT_MILLIS)
                .build(),
        )
    }

    /** Notification usage, so silent mode is respected. */
    private suspend fun playSound() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) ?: return
        val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
        ringtone.audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        ringtone.play()
        delay(SOUND_MILLIS) // Keeps the process awake until it has been heard.
        ringtone.stop()
    }

    private companion object {
        const val CHANNEL_ID = "rest"
        const val NOTIFICATION_ID = 1
        const val NOTIFICATION_TIMEOUT_MILLIS = 5 * 60 * 1000L
        const val SOUND_MILLIS = 2_000L
    }
}
