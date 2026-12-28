package io.github.danix29.irontier.data.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.content.pm.Signature
import android.content.pm.SigningInfo
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.device.AppVisibility
import java.io.File
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
class PackageApkInstallerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val visibility = AppVisibility()
    private val results = mutableListOf<InstallResult>()
    private val installer = PackageApkInstaller(context, visibility)
    private val sessions get() = context.packageManager.packageInstaller.mySessions

    private fun answer(status: Int, question: Intent? = null) {
        val answer = Intent().putExtra(PackageInstaller.EXTRA_STATUS, status).putExtra(Intent.EXTRA_INTENT, question)
        sessions.firstOrNull()?.let { answer.putExtra(PackageInstaller.EXTRA_SESSION_ID, it.sessionId) }
        installer.resultOf(answer)?.let(results::add)
    }

    private fun opened() = shadowOf(context as Application).nextStartedActivity?.action

    @Test
    fun `the question of Android opens only while the app is on the screen`() {
        val question = Intent("confirm")

        answer(PackageInstaller.STATUS_PENDING_USER_ACTION, question)
        assertNull(opened())
        visibility.isVisible = true
        answer(PackageInstaller.STATUS_PENDING_USER_ACTION, question)

        assertEquals("confirm", opened())
        assertEquals(listOf(InstallResult.NEEDS_USER, InstallResult.NEEDS_USER), results)
    }

    @Test
    fun `a question nobody can see is withdrawn`() {
        context.packageManager.packageInstaller.createSession(SessionParams(SessionParams.MODE_FULL_INSTALL))

        answer(PackageInstaller.STATUS_PENDING_USER_ACTION, Intent("confirm"))

        assertEquals(0, sessions.size)
    }

    @Test
    fun `nothing is left halfway when the file cannot be read`() = runBlocking {
        val error = runCatching { installer.install(File("missing.apk")) }.exceptionOrNull()

        assertTrue("$error", error is IOException)
        assertEquals(0, sessions.size)
    }

    @Test
    fun `only this app, in the version announced and with its signature, can replace it`() {
        val ours = Signature("aa")
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).signingInfo = signedBy(ours)
        val apk = File("irontier.apk")
        fun isReplacement(name: String = context.packageName, version: Long = 3, signer: Signature? = ours): Boolean {
            val info = PackageInfo().apply {
                packageName = name
                longVersionCode = version
                signingInfo = signer?.let(::signedBy)
            }
            shadowOf(context.packageManager).setPackageArchiveInfo(apk.path, info)
            return installer.isReplacement(apk, 3)
        }

        assertTrue(isReplacement())
        assertFalse(isReplacement(name = "com.example"))
        assertFalse(isReplacement(version = 4))
        assertFalse(isReplacement(signer = Signature("bb")))
        assertTrue("Android checks it anyway when it installs it", isReplacement(signer = null))
        assertFalse("not an APK", installer.isReplacement(File("other.apk"), 3))
    }

    private fun signedBy(signature: Signature) = Shadow.newInstanceOf(SigningInfo::class.java).also {
        shadowOf(it).setSignatures(arrayOf(signature))
        shadowOf(it).setPastSigningCertificates(arrayOf(signature))
    }

    @Test
    fun `only a file that will never work is rejected`() {
        answer(PackageInstaller.STATUS_SUCCESS)
        assertEquals(emptyList<InstallResult>(), results)

        listOf(
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
        ).forEach { answer(it) }
        assertEquals(List(3) { InstallResult.REJECTED }, results)
        results.clear()

        listOf(
            PackageInstaller.STATUS_FAILURE_ABORTED,
            PackageInstaller.STATUS_FAILURE_STORAGE,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
        ).forEach { answer(it) }
        assertEquals(List(3) { InstallResult.NEEDS_USER }, results)
    }
}
