package io.github.danix29.irontier.data.update

import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.dataStoreIn
import io.github.danix29.irontier.domain.update.AppVersion
import io.github.danix29.irontier.domain.update.CheckResult
import io.github.danix29.irontier.domain.update.UpdateState
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.SupervisorJob
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import okio.Buffer
import okio.ByteString.Companion.toByteString
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SelfUpdaterTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val apk = ByteArray(100_000) { (it % 251).toByte() }
    private val server = MockWebServer()
    private val asked = CopyOnWriteArrayList<String>()
    private var release: String? = manifest(3, "0.3.0")
    private var served = apk
    private var now: Instant = NOW
    private val clock = object : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val installer = FakeInstaller()
    private val store by lazy { dataStoreIn(folder.newFolder("preferences")) }
    private val downloads by lazy { File(folder.root, "update") }

    private fun manifest(code: Int, name: String, sha256: String = apk.toByteString().sha256().hex(), bytes: Int = apk.size) =
        """{"versionCode":$code,"versionName":"$name","bytes":$bytes,"sha256":"$sha256","added":"later"}"""

    private class FakeInstaller : ApkInstaller {
        override var isAllowed = true
        override var isSilent = true
        override var onResult: (InstallResult) -> Unit = {}
        val installed = CopyOnWriteArrayList<ByteArray>()

        override suspend fun install(apk: File) {
            installed += apk.readBytes()
        }
    }

    @Before
    fun serve() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                asked += request.url.encodedPath
                return when (request.url.encodedPath) {
                    "/android/version" -> redirect("/files/irontier.json")
                    "/android" -> redirect("/files/irontier.apk")
                    "/files/irontier.json" -> release?.let { MockResponse(body = it) } ?: MockResponse(code = 404)
                    "/files/irontier.apk" -> MockResponse.Builder().body(Buffer().write(served)).build()
                    else -> MockResponse(code = 500)
                }
            }

            private fun redirect(path: String) = MockResponse.Builder().code(302).setHeader("Location", server.url(path).toString()).build()
        }
        server.start()
    }

    @After
    fun close() = server.close()

    private fun updater(code: Int = 2, isEnabled: Boolean = true) = SelfUpdater(
        InstalledApp(AppVersion(code, "0.2.0"), isEnabled),
        ReleaseSource(OkHttpClient(), server.url("/")),
        installer,
        UpdatePreferences(store),
        downloads,
        scope,
        clock,
    )

    private suspend fun settle() = scope.coroutineContext.job.children.toList().joinAll()

    private suspend fun SelfUpdater.shown() = apply {
        onShown()
        settle()
    }

    private suspend fun SelfUpdater.hidden(isIdle: Boolean = true) = apply {
        onHidden(isIdle)
        settle()
    }

    private val ready = UpdateState.Ready(AppVersion(3, "0.3.0"), installsAlone = true)

    @Test
    fun `opening the app downloads a new version and closing it installs it`() = runBlocking {
        val updater = updater().shown()

        assertEquals(ready, updater.state.value)
        assertEquals("nothing is installed while the app is in use", 0, installer.installed.size)
        updater.hidden()
        assertArrayEquals(apk, installer.installed.single())
    }

    @Test
    fun `closing the app in the middle of something installs nothing`() = runBlocking {
        updater().shown().hidden(isIdle = false)

        assertEquals(0, installer.installed.size)
    }

    @Test
    fun `it looks again only after some hours, and remembers what it downloaded`() = runBlocking {
        updater().shown()
        asked.clear()

        now = NOW + Duration.ofHours(11)
        val reopened = updater().shown()

        assertEquals(emptyList<String>(), asked)
        assertEquals(ready, reopened.state.value)

        now = NOW + Duration.ofHours(13)
        reopened.shown()
        assertEquals("the same version is not downloaded twice", listOf("/android/version", "/files/irontier.json"), asked)
        assertEquals(ready, reopened.state.value)
    }

    @Test
    fun `a clock moved back does not stop the checks`() = runBlocking {
        updater().shown()
        asked.clear()
        now = NOW - Duration.ofDays(400)

        updater().shown()

        assertTrue(asked.isNotEmpty())
    }

    @Test
    fun `after updating, the download is deleted`() = runBlocking {
        updater().shown()
        assertTrue(downloads.listFiles()!!.isNotEmpty())

        val updated = updater(code = 3).shown()

        assertEquals(UpdateState.None, updated.state.value)
        assertEquals(0, downloads.listFiles()!!.size)
    }

    @Test
    fun `the same version, an older one or none at all changes nothing`() = runBlocking {
        for (answer in listOf(manifest(2, "0.2.0"), manifest(1, "0.1.0"), null)) {
            release = answer
            assertEquals("$answer", CheckResult.UP_TO_DATE, updater().check())
        }
        assertFalse("/android" in asked)
    }

    @Test
    fun `a damaged or endless download is never installed`() = runBlocking {
        val updater = updater()
        for (body in listOf(apk.copyOf(apk.size - 1), apk + 1, apk.copyOf().also { it[7] = 99 }, "<html>".encodeToByteArray())) {
            served = body
            assertEquals(CheckResult.FAILED, updater.check())
            assertEquals(UpdateState.None, updater.state.value)
            assertEquals(0, downloads.listFiles().orEmpty().size)
        }
    }

    @Test
    fun `a manifest that makes no sense is a failure, not a crash`() = runBlocking {
        val sha = "0".repeat(64)
        val answers = listOf(
            "", "[]", "<html>", manifest(3, "../../x"), manifest(3, "0.3.0", sha256 = "abc"), manifest(3, "0.3.0", sha, bytes = 0),
            manifest(3, "0.3.0", sha, bytes = Int.MAX_VALUE), manifest(3, "0.3.0", sha, bytes = -1),
        )
        for (answer in answers) {
            release = answer
            assertEquals(answer, CheckResult.FAILED, updater().check())
        }
        assertFalse("/android" in asked)
    }

    @Test
    fun `without connection the next opening tries again`() = runBlocking {
        val good = release
        release = "broken"
        updater().shown()
        release = good

        assertEquals(ready, updater().shown().state.value)
    }

    @Test
    fun `turned off, it looks only when asked and never installs alone`() = runBlocking {
        val updater = updater()
        updater.setAutomatic(false)
        updater.shown()
        assertEquals(emptyList<String>(), asked)

        assertEquals(CheckResult.READY, updater.check())
        updater.hidden()
        assertEquals(0, installer.installed.size)
        updater.install()
        settle()
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `while Android wants a confirmation it waits for the user`() = runBlocking {
        installer.isSilent = false
        val updater = updater().shown().hidden()

        assertEquals(ready.copy(installsAlone = false), updater.state.value)
        assertEquals(0, installer.installed.size)
    }

    @Test
    fun `if Android asks anyway, it does not insist every time the app closes`() = runBlocking {
        val updater = updater().shown().hidden()
        installer.onResult(InstallResult.NEEDS_USER)
        settle()

        updater.hidden()

        assertEquals(ready.copy(installsAlone = false), updater.state.value)
        assertEquals(1, installer.installed.size)
    }

    /** For example, signed with another key: downloading it every day would never fix it. */
    @Test
    fun `a version Android rejects is not downloaded again until there is another`() = runBlocking {
        val updater = updater().shown().hidden()
        installer.onResult(InstallResult.REJECTED)
        settle()
        assertEquals(UpdateState.None, updater.state.value)
        assertEquals(0, downloads.listFiles()!!.size)
        asked.clear()

        now = NOW + Duration.ofDays(1)
        updater.shown()
        assertFalse("/android" in asked)

        now = NOW + Duration.ofDays(2)
        release = manifest(4, "0.4.0")
        assertEquals(ready.copy(version = AppVersion(4, "0.4.0")), updater.shown().state.value)
    }

    @Test
    fun `a development build never replaces itself`() = runBlocking {
        val updater = updater(isEnabled = false).shown()

        assertEquals(CheckResult.UP_TO_DATE, updater.check())
        assertEquals(emptyList<String>(), asked)
        assertTrue(updater.isAutomatic.first())
    }
}
