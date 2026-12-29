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
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.HashingSource
import okio.blackholeSink
import okio.buffer
import okio.source

/** @property isUpdatable false in development builds, which are another app for Android. */
internal class InstalledApp(val version: AppVersion, val isUpdatable: Boolean)

internal class SelfUpdater(
    private val app: InstalledApp,
    private val source: ReleaseSource,
    private val key: ReleaseKey,
    private val installer: ApkInstaller,
    private val preferences: UpdatePreferences,
    private val folder: File,
    private val scope: CoroutineScope,
    private val clock: Clock,
) : AppUpdater, InstallListener {
    override val installed: AppVersion = app.version

    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.None)
    override val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    override val isAutomatic: Flow<Boolean> = preferences.isAutomatic
    override val isAllowed: Boolean get() = installer.isAllowed

    private val mutex = Mutex()
    private val apk = File(folder, "irontier.apk")
    private val details = File(folder, "irontier.json")
    private val signature = File(folder, "irontier.json.sig")

    /** When the file was last handed to Android, which takes a moment to answer. */
    private var handedOver: Instant? = null

    override suspend fun setAutomatic(isAutomatic: Boolean) {
        preferences.setAutomatic(isAutomatic)
        mutex.withLock { restore() }
    }

    override fun onShown() = launchExclusively {
        restore()
        if (!app.isUpdatable || !preferences.isAutomatic.first() || !isDue()) return@launchExclusively
        if (look(isManual = false) == CheckResult.FAILED) preferences.failed(clock.instant())
    }

    /** It goes on if whoever asked leaves: a download left halfway would be wasted. */
    override suspend fun check(): CheckResult = scope.async { mutex.withLock { look(isManual = true) } }.await()

    override fun onHidden(isIdle: Boolean) = launchExclusively {
        if (!isIdle || mutableState.value !is UpdateState.Ready) return@launchExclusively
        restore() // The user may have changed the permission since the app was opened.
        if ((mutableState.value as? UpdateState.Ready)?.installsAlone == true) startInstalling()
    }

    override fun install() = launchExclusively {
        if (mutableState.value is UpdateState.Ready) startInstalling()
    }

    private fun launchExclusively(action: suspend () -> Unit) {
        scope.launch { exclusively(action) }
    }

    private suspend fun exclusively(action: suspend () -> Unit) = try {
        mutex.withLock { action() }
    } catch (error: IOException) { // A phone without space cannot even save the preferences.
        Log.w(TAG, "update postponed", error)
        Unit
    }

    private suspend fun isDue(): Boolean =
        isPast(preferences.lastCheck(), CHECK_INTERVAL) && isPast(preferences.lastFailure(), RETRY_INTERVAL)

    /** Also when the clock has been moved back. */
    private fun isPast(moment: Instant?, wait: Duration): Boolean {
        val elapsed = Duration.between(moment ?: return true, clock.instant())
        return elapsed.isNegative || elapsed >= wait
    }

    private suspend fun look(isManual: Boolean): CheckResult {
        if (!app.isUpdatable) return CheckResult.UP_TO_DATE
        return try {
            val manifest = source.latest()
            val release = manifest?.release
            when {
                release == null || release.versionCode <= installed.code -> discard()
                !isManual && release.sha256 == preferences.rejected() -> Unit
                release != downloaded() -> download(manifest)
            }
            preferences.checked(clock.instant())
            restore()
            if (mutableState.value is UpdateState.Ready) CheckResult.READY else CheckResult.UP_TO_DATE
        } catch (error: IOException) { // No connection, no space or a broken file.
            Log.i(TAG, "no update: ${error.message}")
            restore()
            CheckResult.FAILED
        }
    }

    private suspend fun download(manifest: Manifest) {
        discard()
        val release = manifest.release
        val proof = source.signature()
        if (!isAuthentic(manifest, proof)) throw IOException("the manifest is not signed by the author")
        mutableState.value = UpdateState.Downloading(release.version)
        withContext(Dispatchers.IO) { if (!folder.isDirectory && !folder.mkdirs()) throw IOException("no folder for the download") }
        source.download(release, apk)
        if (!withContext(Dispatchers.IO) { installer.isReplacement(apk, release.versionCode) }) {
            preferences.reject(release.sha256)
            throw IOException("the file is not this app")
        }
        withContext(Dispatchers.IO) {
            signature.writeBytes(proof)
            details.writeBytes(manifest.bytes)
        }
    }

    private suspend fun isAuthentic(manifest: Manifest, proof: ByteArray): Boolean =
        withContext(Dispatchers.Default) { key.isAuthentic(manifest.bytes, proof) }

    /** The state is always what is on the disk, whatever happened before. */
    private suspend fun restore() {
        val release = downloaded()
        if (release == null || release.versionCode <= installed.code) return discard()
        val installsAlone = preferences.isAutomatic.first() && installer.isSilent && release.sha256 != preferences.confirmed()
        mutableState.value = UpdateState.Ready(release.version, installsAlone)
    }

    /** Null also when the signature does not match, so what is installed has always just been checked. */
    private suspend fun downloaded(): Release? = withContext(Dispatchers.IO) {
        try {
            val manifest = Manifest(details.readBytes())
            manifest.release.takeIf { apk.length() == it.bytes && isAuthentic(manifest, signature.readBytes()) }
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

    private suspend fun startInstalling() {
        if (!isPast(handedOver, ANSWER_TIME)) return // A second tap would undo the first one.
        val release = downloaded() ?: return discard()
        if (withContext(Dispatchers.IO) { apk.sha256() } != release.sha256) return discard()
        try {
            installer.install(apk)
            handedOver = clock.instant()
        } catch (error: IOException) {
            Log.w(TAG, "the update could not be handed to Android", error)
            waitForUser()
        }
    }

    override suspend fun finished(result: InstallResult) = exclusively {
        when (result) {
            InstallResult.NEEDS_USER -> waitForUser()
            InstallResult.REJECTED -> {
                downloaded()?.let { preferences.reject(it.sha256) }
                discard()
            }
        }
    }

    /** Android decides case by case whether an update is silent. Once it says no, closing the app must not ask again. */
    private suspend fun waitForUser() {
        downloaded()?.let { preferences.confirm(it.sha256) }
        restore()
    }

    private fun File.sha256(): String = source().use { file ->
        HashingSource.sha256(file).also { it.buffer().readAll(blackholeSink()) }.hash.hex()
    }

    private companion object {
        const val TAG = "SelfUpdater"
        val CHECK_INTERVAL: Duration = Duration.ofHours(12)
        val RETRY_INTERVAL: Duration = Duration.ofMinutes(30)
        val ANSWER_TIME: Duration = Duration.ofSeconds(3)
    }
}
