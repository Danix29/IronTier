package io.github.danix29.irontier.data.device

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.getSystemService
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.MainActivity
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.session.RestTimer
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One alarm per rest, with no service and no wake lock, so the phone can sleep in between.
 *
 * With permission it is an alarm clock: exact even in Doze. Without it, an exact in-process alarm covers the time the
 * app is in use and an inexact one, which may be late, covers the rest.
 */
@Singleton
internal class AlarmRestTimer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val alerts: RestAlerts,
    private val clock: Clock,
) : RestTimer {
    private val alarms = checkNotNull(context.getSystemService<AlarmManager>())
    private var inProcessAlarm: AlarmManager.OnAlarmListener? = null

    /** The session, the notification and an import may change it at the same time, from different threads. */
    private val changing = Mutex()

    override val rest: Flow<RestPeriod?> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { stored ->
            val endsAt = stored[ENDS_AT] ?: return@map null
            RestPeriod(Instant.ofEpochMilli(endsAt), Duration.ofMillis(stored[TOTAL] ?: 0))
        }
        .distinctUntilChanged()

    override suspend fun start(duration: Duration) = changing.withLock {
        if (duration <= Duration.ZERO) clear() else schedule(RestPeriod(clock.instant() + duration, duration))
    }

    override suspend fun extend(by: Duration) = changing.withLock {
        val current = rest.first()
        val now = clock.instant()
        if (current != null && !current.isOver(now)) {
            val endsAt = current.endsAt + by
            if (endsAt <= now) clear() else schedule(RestPeriod(endsAt, current.total + by))
        }
    }

    override suspend fun stop() = changing.withLock { clear() }

    private suspend fun clear() {
        cancelAlarms()
        alerts.dismiss()
        dataStore.edit {
            it.remove(ENDS_AT)
            it.remove(TOTAL)
        }
    }

    private suspend fun schedule(rest: RestPeriod) {
        cancelAlarms()
        alerts.dismiss()
        val endsAt = rest.endsAt.toEpochMilli()
        dataStore.edit {
            it[ENDS_AT] = endsAt
            it[TOTAL] = rest.total.toMillis()
        }
        if (!scheduleAlarmClock(endsAt)) scheduleWithoutPermission(endsAt)
    }

    /** Returns false when exact alarms are not allowed (Android 12+). */
    private fun scheduleAlarmClock(endsAt: Long): Boolean {
        if (!AlarmManagerCompat.canScheduleExactAlarms(alarms)) return false
        return try {
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(endsAt, openApp()), alarmIntent(endsAt))
            true
        } catch (error: SecurityException) { // The user can revoke it between the check and the call.
            Log.w(TAG, "exact alarm rejected", error)
            false
        }
    }

    private fun scheduleWithoutPermission(endsAt: Long) {
        val listener = AlarmManager.OnAlarmListener {
            alarms.cancel(alarmIntent(endsAt))
            context.sendBroadcast(intentFor(endsAt))
        }
        inProcessAlarm = listener
        alarms.setExact(AlarmManager.RTC_WAKEUP, endsAt, TAG, listener, Handler(Looper.getMainLooper()))
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endsAt, alarmIntent(endsAt))
    }

    private fun cancelAlarms() {
        alarms.cancel(alarmIntent(endsAt = 0))
        inProcessAlarm?.let(alarms::cancel)
        inProcessAlarm = null
    }

    private fun intentFor(endsAt: Long) =
        Intent(context, RestAlarmReceiver::class.java).putExtra(RestAlarmReceiver.EXTRA_ENDS_AT, endsAt)

    /** Extras do not count for equality, so there is only ever one. */
    private fun alarmIntent(endsAt: Long): PendingIntent = PendingIntent.getBroadcast(
        context, 0, intentFor(endsAt), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    private companion object {
        const val TAG = "AlarmRestTimer"
        val ENDS_AT = longPreferencesKey("rest_ends_at")
        val TOTAL = longPreferencesKey("rest_total")
    }
}
