package io.github.danix29.irontier.data.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.util.Log
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.data.device.AppVisibility
import io.github.danix29.irontier.di.ApplicationScope
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** There is none for success: Android closes the app to replace it. */
internal enum class InstallResult { NEEDS_USER, REJECTED }

internal interface ApkInstaller {
    /** Whether the user lets this app install packages. */
    val isAllowed: Boolean

    /** Whether Android can replace this app without asking. */
    val isSilent: Boolean

    /** Whether the file is this same app, in that version and signed by the same person. */
    fun isReplacement(apk: File, versionCode: Int): Boolean

    /** Hands the file to Android, which only accepts it with the signature of the installed app. */
    suspend fun install(apk: File)
}

/** Who has to know how an installation ended, even if Android had to start the app again to say it. */
internal interface InstallListener {
    suspend fun finished(result: InstallResult)
}

@Singleton
internal class PackageApkInstaller @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val visibility: AppVisibility,
) : ApkInstaller {
    override val isAllowed: Boolean get() = context.packageManager.canRequestPackageInstalls()

    override val isSilent: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isAllowed

    override fun isReplacement(apk: File, versionCode: Int): Boolean {
        val packages = context.packageManager
        @Suppress("DEPRECATION") // The only one before Android 9.
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val candidate = packages.getPackageArchiveInfo(apk.path, flags) ?: return false
        if (candidate.packageName != context.packageName || PackageInfoCompat.getLongVersionCode(candidate) != versionCode.toLong()) return false
        val signers = candidate.signers()
        // Some versions of Android cannot read them from a file. It checks them anyway when it installs it.
        return signers.isEmpty() || signers.containsAll(packages.getPackageInfo(context.packageName, flags).signers())
    }

    /** With the previous ones, if the key has changed. */
    private fun PackageInfo.signers(): Set<Signature> {
        @Suppress("DEPRECATION")
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingInfo?.run { if (hasMultipleSigners()) apkContentsSigners else signingCertificateHistory }
        } else {
            signatures
        }
        return signers.orEmpty().filterNotNull().toSet()
    }

    override suspend fun install(apk: File) = withContext(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        try {
            abandonAll() // Of an attempt left halfway.
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("irontier.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                session.commit(resultIntent(id).intentSender)
            }
        } catch (error: IOException) {
            abandonAll()
            throw error
        } catch (error: RuntimeException) { // Some manufacturers and company policies forbid it.
            abandonAll()
            throw IOException("Android did not accept the installation", error)
        }
    }

    private fun abandonAll() {
        val installer = context.packageManager.packageInstaller
        try {
            installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
        } catch (error: RuntimeException) { // It has just ended by itself.
            Log.i(TAG, "a session could not be abandoned", error)
        }
    }

    /** Mutable because Android writes the result in it. It can only reach our own receiver. */
    private fun resultIntent(sessionId: Int): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(context, InstallResultReceiver::class.java)
        return PendingIntent.getBroadcast(context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

    /** What the answer of Android means. Null when there is nothing to do. */
    fun resultOf(answer: Intent): InstallResult? =
        when (val status = answer.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> null
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val question = IntentCompat.getParcelableExtra(answer, Intent.EXTRA_INTENT, Intent::class.java)
                // Nobody would see it with the app closed, and the installation would wait forever.
                if (question != null && visibility.isVisible) ask(question) else abandonAll()
                InstallResult.NEEDS_USER
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            -> {
                Log.w(TAG, "update rejected: status $status")
                InstallResult.REJECTED
            }
            else -> { // Cancelled, blocked or without space: the user can try again.
                Log.i(TAG, "update not installed: status $status")
                InstallResult.NEEDS_USER
            }
        }

    private fun ask(question: Intent) = try {
        context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (error: ActivityNotFoundException) {
        Log.w(TAG, "nobody can confirm the update", error)
    }

    private companion object {
        const val TAG = "ApkInstaller"
    }
}

@AndroidEntryPoint
internal class InstallResultReceiver : BroadcastReceiver() {
    @Inject lateinit var installer: PackageApkInstaller

    @Inject lateinit var listener: InstallListener

    @Inject @ApplicationScope lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val result = installer.resultOf(intent) ?: return
        // Android may freeze the app as soon as this returns.
        val pending = goAsync()
        scope.launch {
            try {
                listener.finished(result)
            } finally {
                pending.finish()
            }
        }
    }
}
