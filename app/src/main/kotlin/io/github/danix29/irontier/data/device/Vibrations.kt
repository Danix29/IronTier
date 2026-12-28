package io.github.danix29.irontier.data.device

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.getSystemService
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.social.RoomSignals
import javax.inject.Inject
import kotlinx.coroutines.flow.first

internal class Vibrations @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) : RoomSignals {
    suspend fun restFinished() = play(REST_FINISHED)

    override suspend fun partnerRests() = play(PARTNER_RESTS)

    override suspend fun partnerRecord() = play(PARTNER_RECORD)

    /** Alarm usage: other kinds are muted in the background or in silent mode, which is how phones go to the gym. */
    private suspend fun play(pattern: LongArray) {
        if (!settings.settings.first().restVibration) return
        val effect = VibrationEffect.createWaveform(pattern, -1)
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService<VibratorManager>()?.defaultVibrator
        } else {
            context.getSystemService<Vibrator>()
        } ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attributes)
        }
    }

    private companion object {
        val REST_FINISHED = longArrayOf(0, 350, 150, 350, 150, 600)

        /** Short and soft: it is someone else's rest. */
        val PARTNER_RESTS = longArrayOf(0, 60)
        val PARTNER_RECORD = longArrayOf(0, 60, 80, 60, 80, 180)
    }
}
