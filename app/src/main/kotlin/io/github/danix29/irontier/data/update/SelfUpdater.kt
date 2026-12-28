package io.github.danix29.irontier.data.update

import android.util.Log
import io.github.danix29.irontier.domain.update.AppUpdater
import io.github.danix29.irontier.domain.update.AppVersion
import io.github.danix29.irontier.domain.update.CheckResult
import io.github.danix29.irontier.domain.update.UpdateState
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** @property isUpdatable false in development builds, which are another app for Android. */
internal class InstalledApp(val version: AppVersion, val isUpdatable: Boolean)

internal class SelfUpdater(
    private val app: InstalledApp,
    private val source: ReleaseSource,
    private val installer: ApkInstaller,
    private val preferences: UpdatePreferences,
    private val folder: File,
    private val scope: CoroutineScope,
    private val clock: Clock,
) : AppUpdater {
    override val installed: AppVersion = app.version

    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.None)
    override val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    override val isAutomatic: Flow<Boolean> = preferences.isAutomatic
    override val isAllowed: Boolean get() = installer.isAllowed

    private val mutex = Mutex()
    private val apk = File(folder, "irontier.apk")
    private val details = File(folder, "irontier.json")

    /** Android decides case by case whether an update is silent. Once it says no, closing the app must not ask again. */
    private var asksAnyway = false

    init {
        installer.onResult = { result -> launchExclusively { finished(result) } }
    }

    override suspend fun setAutomatic(isAutomatic: Boolean) {
        preferences.setAutomatic(isAutomatic)
        mutex.withLock { restore() }
    }

    override fun onShown() = launchExclusively {
        restore()
        if (!app.isUpdatable || !preferences.isAutomatic.first() || !isDue()) return@launchExclusively
        look(isManual = false)
    }

    override suspend fun check(): CheckResult = mutex.withLock { look(isManual = true) }

    override fun onHidden(isIdle: Boolean) = launchExclusively {
        if (!isIdle || mutableState.value !is UpdateState.Ready) return@launchExclusively
        restore() // The user may have changed the permission since the app was opened.
        if ((mutableState.value as? UpdateState.Ready)?.installsAlone == true) startInstalling()
    }

    override fun install() = launchExclusively {
        if (mutableState.value is UpdateState.Ready) startInstalling()
    }

    private fun launchExclusively(action: suspend () -> Unit) {
        scope.launch {
            try {
                mutex.withLock { action() }
            } catch (error: IOException) { // A phone without space cannot even save the preferences.
                Log.w(TAG, "update postponed", error)
            }
        }
    }

    private suspend fun isDue(): Boolean {
        val elapsed = Duration.between(preferences.lastCheck() ?: return true, clock.instant())
        return elapsed.isNegative || elapsed >= CHECK_INTERVAL
    }

    private suspend fun look(isManual: Boolean): CheckResult {
        if (!app.isUpdatable) return CheckResult.UP_TO_DATE
        return try {
            val release = source.latest()
            when {
                release == null || release.versionCode <= installed.code -> discard()
                !isManual && release.versionCode == preferences.rejected() -> Unit
                release != downloaded() -> download(release)
            }
            preferences.checked(clock.instant())
            restore()
            if (mutableState.value is UpdateState.Ready) CheckResult.READY else CheckResult.UP_TO_DATE
        } catch (error: IOException) { // No connection, no space or a broken file. The next opening tries again.
            Log.i(TAG, "no update: ${error.message}")
            restore()
            CheckResult.FAILED
        }
    }

    private suspend fun download(release: Release) {
        discard()
        mutableState.value = UpdateState.Downloading(release.version)
        withContext(Dispatchers.IO) { if (!folder.isDirectory && !folder.mkdirs()) throw IOException("no folder for the download") }
        source.download(release, apk)
        withContext(Dispatchers.IO) { details.writeText(release.encode()) }
    }

    /** The state is always what is on the disk, whatever happened before. */
    private suspend fun restore() {
        val release = downloaded()
        if (release == null || release.versionCode <= installed.code) return discard()
        val installsAlone = preferences.isAutomatic.first() && installer.isSilent && !asksAnyway
        mutableState.value = UpdateState.Ready(release.version, installsAlone)
    }

    private suspend fun downloaded(): Release? = withContext(Dispatchers.IO) {
        try {
            Release.decode(details.readText()).takeIf { apk.length() == it.bytes }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private suspend fun discard() {
        withContext(Dispatchers.IO) { folder.listFiles()?.forEach { it.delete() } }
        mutableState.value = UpdateState.None
    }

    private suspend fun startInstalling() = try {
        installer.install(apk)
    } catch (error: IOException) {
        Log.w(TAG, "the update could not be handed to Android", error)
        asksAnyway = true
        restore()
    }

    private suspend fun finished(result: InstallResult) {
        when (result) {
            InstallResult.NEEDS_USER -> {
                asksAnyway = true
                restore()
            }
            InstallResult.REJECTED -> {
                downloaded()?.let { preferences.reject(it.versionCode) }
                discard()
            }
        }
    }

    private companion object {
        const val TAG = "SelfUpdater"
        val CHECK_INTERVAL: Duration = Duration.ofHours(12)
    }
}
