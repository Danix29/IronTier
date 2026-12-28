package io.github.danix29.irontier.data.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.test.core.app.ApplicationProvider
import io.github.danix29.irontier.data.device.AppVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PackageApkInstallerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val visibility = AppVisibility()
    private val results = mutableListOf<InstallResult>()
    private val installer = PackageApkInstaller(context, visibility).apply { onResult = results::add }

    private fun answer(status: Int, question: Intent? = null) =
        installer.handle(Intent().putExtra(PackageInstaller.EXTRA_STATUS, status).putExtra(Intent.EXTRA_INTENT, question))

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
