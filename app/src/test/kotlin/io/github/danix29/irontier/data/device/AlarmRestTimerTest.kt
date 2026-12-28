package io.github.danix29.irontier.data.device

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.location.Location
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.data.preferences.UserPreferencesStore
import io.github.danix29.irontier.domain.session.RestPeriod
import io.github.danix29.irontier.domain.settings.TrainingSettings
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager

@RunWith(RobolectricTestRunner::class)
class AlarmRestTimerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val visibility = AppVisibility()
    private var now = Instant.parse("2026-12-28T12:00:00Z")
    private val clock = object : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }
    private val preferences by lazy { dataStoreIn(folder.root) }
    private val settings by lazy { UserPreferencesStore(preferences) }
    private val alerts by lazy { RestAlerts(context, settings, visibility, Vibrations(context, settings)) {} }
    private val timer by lazy { AlarmRestTimer(context, preferences, alerts, clock) }

    private fun allowExactAlarms(allowed: Boolean) = ShadowAlarmManager.setCanScheduleExactAlarms(allowed)

    @After
    fun reset() = ShadowAlarmManager.reset()

    @Test
    fun `with permission the rest is a single alarm clock`() = runTest {
        allowExactAlarms(true)
        timer.start(Duration.ofSeconds(120))
        timer.start(Duration.ofSeconds(90))

        val alarm = alarms.scheduledAlarms.single()
        assertEquals(now.plusSeconds(90).toEpochMilli(), alarm.triggerAtMs)
        assertNotNull(alarm.alarmClockInfo)
        assertEquals(RestPeriod(now.plusSeconds(90), Duration.ofSeconds(90)), timer.rest.first())
    }

    @Test
    fun `without permission it degrades instead of crashing`() = runTest {
        allowExactAlarms(false)
        timer.start(Duration.ofSeconds(90))

        assertEquals(2, alarms.scheduledAlarms.size)
        assertTrue(alarms.scheduledAlarms.all { it.alarmClockInfo == null })

        timer.stop()
        assertTrue(alarms.scheduledAlarms.isEmpty())
        assertNull(timer.rest.first())
    }

    @Test
    fun `the rest can be extended and shortened`() = runTest {
        allowExactAlarms(true)
        timer.start(Duration.ofSeconds(60))
        now = now.plusSeconds(20)

        timer.extend(Duration.ofSeconds(15))
        assertEquals(Duration.ofSeconds(55), timer.rest.first()!!.remaining(now))

        timer.extend(Duration.ofSeconds(-60))
        assertNull(timer.rest.first())
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `a finished rest cannot be extended`() = runTest {
        allowExactAlarms(true)
        timer.start(Duration.ofSeconds(60))
        now = now.plusSeconds(61)

        timer.extend(Duration.ofSeconds(15))

        assertTrue(timer.rest.first()!!.isOver(now))
    }

    @Test
    fun `it notifies once, and only when the app is not on screen`() = runTest {
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        settings.save(TrainingSettings(restSound = false))
        visibility.isVisible = true
        alerts.restFinished(endsAt = 1)
        assertEquals(0, notifications.size())

        visibility.isVisible = false
        alerts.restFinished(endsAt = 1)
        assertEquals(0, notifications.size())

        alerts.restFinished(endsAt = 2)
        assertEquals(1, notifications.size())
        alerts.dismiss()
        assertEquals(0, notifications.size())
    }

    @Test
    fun `locations keep their mock flag and need an accuracy`() {
        val location = Location("gps").apply {
            latitude = 40.0
            longitude = -3.0
            time = 1_000
        }
        assertNull(location.toFix())

        location.accuracy = 12f
        assertFalse(location.toFix()!!.isMock)
        location.isMock = true
        assertTrue(location.toFix()!!.isMock)
    }

    @Test
    fun `a location with impossible numbers is no location`() {
        fun fix(latitude: Double = 40.0, longitude: Double = -3.0, accuracy: Float = 12f) = Location("gps").also {
            it.latitude = latitude
            it.longitude = longitude
            it.accuracy = accuracy
        }.toFix()

        assertEquals(12.0, fix()!!.accuracyMeters, 0.0)
        assertNull(fix(accuracy = Float.NaN))
        assertNull(fix(accuracy = Float.POSITIVE_INFINITY))
        assertNull(fix(accuracy = -1f))
        assertNull(fix(latitude = Double.NaN))
        assertNull(fix(latitude = 91.0))
        assertNull(fix(longitude = 181.0))
    }

    @Test
    fun `a sound that cannot be played does not lose the rest`() = runTest {
        shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        settings.save(TrainingSettings(restSound = true))
        val broken = RestAlerts(context, settings, visibility, Vibrations(context, settings)) { error("no media player") }

        broken.restFinished(endsAt = 1)

        assertEquals(1, notifications.size())
    }
}
