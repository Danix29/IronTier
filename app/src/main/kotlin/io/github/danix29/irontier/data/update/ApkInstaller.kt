package io.github.danix29.irontier.data.update

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.content.IntentCompat
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.danix29.irontier.data.device.AppVisibility
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** There is none for success: Android closes the app to replace it. */
internal enum class InstallResult { NEEDS_USER, REJECTED }

internal interface ApkInstaller {
    /** Whether the user lets this app install packages. */
    val isAllowed: Boolean

    /** Whether Android can replace this app without asking. */
    val isSilent: Boolean

    var onResult: (InstallResult) -> Unit

    /** Hands the file to Android, which only accepts it with the signature of the installed app. */
    suspend fun install(apk: File)
}

@Singleton
internal class PackageApkInstaller @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val visibility: AppVisibility,
) : ApkInstaller {
    override val isAllowed: Boolean get() = context.packageManager.canRequestPackageInstalls()

    override val isSilent: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isAllowed

    override var onResult: (InstallResult) -> Unit = {}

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
            installer.mySessions.forEach { installer.abandonSession(it.sessionId) } // Of an attempt left halfway.
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("irontier.apk", 0, apk.length()).use { output ->
                    apk.inputStream().use { it.copyTo(output) }
                    session.fsync(output)
                }
                session.commit(resultIntent(id).intentSender)
            }
        } catch (error: RuntimeException) { // Some manufacturers and company policies forbid it.
            throw IOException("Android did not accept the installation", error)
        }
    }

    /** Mutable because Android writes the result in it. It can only reach our own receiver. */
    private fun resultIntent(sessionId: Int): PendingIntent {
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val intent = Intent(context, InstallResultReceiver::class.java)
        return PendingIntent.getBroadcast(context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
    }

    fun handle(result: Intent) {
        when (val status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                onResult(InstallResult.NEEDS_USER)
                val question = IntentCompat.getParcelableExtra(result, Intent.EXTRA_INTENT, Intent::class.java)
                if (question != null && visibility.isVisible) ask(question)
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            -> {
                Log.w(TAG, "update rejected: status $status")
                onResult(InstallResult.REJECTED)
            }
            else -> { // Cancelled, blocked or without space: the user can try again.
                Log.i(TAG, "update not installed: status $status")
                onResult(InstallResult.NEEDS_USER)
            }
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

    override fun onReceive(context: Context, intent: Intent) = installer.handle(intent)
}
