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
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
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
    private var elsewhere: String? = null

    /** What is published next to the manifest: the signature of whatever it says, unless a test replaces it. */
    private var signature: (String) -> ByteArray? = { signed(it) }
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
        var isReplacement = true
        val installed = CopyOnWriteArrayList<ByteArray>()

        override fun isReplacement(apk: File, versionCode: Int) = isReplacement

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
                    "/android/version" -> elsewhere?.let(::redirectTo) ?: redirect("/files/irontier.json")
                    "/android" -> redirect("/files/irontier.apk")
                    "/android/signature" -> redirect("/files/irontier.json.sig")
                    "/files/irontier.json.sig" ->
                        signature(release!!)?.let { MockResponse.Builder().body(Buffer().write(it)).build() } ?: MockResponse(code = 404)
                    "/files/irontier.json" -> release?.let { MockResponse(body = it) } ?: MockResponse(code = 404)
                    "/files/irontier.apk" -> MockResponse.Builder().body(Buffer().write(served)).build()
                    else -> MockResponse(code = 500)
                }
            }

            private fun redirect(path: String) = redirectTo(server.url(path).toString())

            private fun redirectTo(url: String) = MockResponse.Builder().code(302).setHeader("Location", url).build()
        }
        server.start()
    }

    @After
    fun close() = server.close()

    private fun updater(code: Int = 2, isEnabled: Boolean = true) = SelfUpdater(
        InstalledApp(AppVersion(code, "0.2.0"), isEnabled),
        ReleaseSource(OkHttpClient(), server.url("/")),
        MlDsaReleaseKey(KEY.spki()),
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
    fun `nothing is downloaded unless the key of the releases signed the manifest`() = runBlocking {
        val signatures = mapOf<String, (String) -> ByteArray?>(
            "none" to { null },
            "empty" to { ByteArray(0) },
            "of another key" to { signed(it, key = keyOf(9)) },
            "of another manifest" to { signed(manifest(3, "0.2.9")) },
            "for another purpose" to { signed(it, context = "irontier-v2") },
            "damaged" to { text -> signed(text).also { it[2_000] = (it[2_000] + 1).toByte() } },
            "with something behind" to { signed(it) + 0 },
        )
        for ((name, wrong) in signatures) {
            signature = wrong
            assertEquals(name, CheckResult.FAILED, updater().check())
        }
        assertFalse("/android" in asked)

        signature = { signed(it) }
        assertEquals("it was not rejected for good", CheckResult.READY, updater().check())
    }

    /** Whoever could write in the cache of the app could also change the manifest that says what the file must be. */
    @Test
    fun `the signature is checked again before installing`() = runBlocking {
        val updater = updater().shown()
        val other = apk.copyOf().also { it[7] = 99 }
        File(downloads, "irontier.apk").writeBytes(other)
        File(downloads, "irontier.json").writeText(manifest(3, "0.3.0", sha256 = other.toByteString().sha256().hex()))

        updater.install()
        settle()

        assertEquals(0, installer.installed.size)
        assertEquals(UpdateState.None, updater.state.value)
    }

    @Test
    fun `what a version without signatures downloaded is not trusted`() = runBlocking {
        updater().shown()
        assertTrue(File(downloads, "irontier.json.sig").delete())

        assertEquals(CheckResult.READY, updater().check())

        assertEquals("downloaded again, now signed", 2, asked.count { it == "/files/irontier.apk" })
    }

    @Test
    fun `the signature is not even asked for without a new version`() = runBlocking {
        updater(code = 3).check()

        assertEquals(listOf("/android/version", "/files/irontier.json"), asked)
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
    fun `without connection it tries again a while later, not every time the app is opened`() = runBlocking {
        val good = release
        release = "broken"
        updater().shown()
        release = good
        asked.clear()

        now = NOW + Duration.ofMinutes(20)
        updater().shown()
        assertEquals(emptyList<String>(), asked)
        assertEquals("the user can always ask", CheckResult.READY, updater().check())
        downloads.deleteRecursively()

        now = NOW + Duration.ofHours(13)
        release = "broken"
        updater().shown()
        release = good
        now += Duration.ofMinutes(31)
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
        updater.finished(InstallResult.NEEDS_USER)

        updater.hidden()

        assertEquals(ready.copy(installsAlone = false), updater.state.value)
        assertEquals("neither after closing the app", ready.copy(installsAlone = false), updater().shown().hidden().state.value)
        assertEquals(1, installer.installed.size)
    }

    /** For example, signed with another key: downloading it every day would never fix it. */
    @Test
    fun `a version Android rejects is not downloaded again until there is another`() = runBlocking {
        val updater = updater().shown().hidden()
        updater.finished(InstallResult.REJECTED)
        assertEquals(UpdateState.None, updater.state.value)
        assertEquals(0, downloads.listFiles()!!.size)
        asked.clear()

        now = NOW + Duration.ofDays(1)
        updater.shown()
        assertFalse("/android" in asked)

        now = NOW + Duration.ofDays(2)
        served = apk.copyOf().also { it[7] = 99 }
        release = manifest(4, "0.4.0", sha256 = served.toByteString().sha256().hex())
        assertEquals(ready.copy(version = AppVersion(4, "0.4.0")), updater.shown().state.value)
    }

    @Test
    fun `the right file of a version is accepted after a wrong one`() = runBlocking {
        installer.isReplacement = false
        assertEquals(UpdateState.None, updater().shown().state.value)
        assertEquals(0, downloads.listFiles().orEmpty().size)
        asked.clear()
        now = NOW + Duration.ofDays(1)
        updater().shown()
        assertFalse("the wrong one is not downloaded twice", "/android" in asked)

        installer.isReplacement = true
        served = apk.copyOf().also { it[7] = 99 }
        release = manifest(3, "0.3.0", sha256 = served.toByteString().sha256().hex())
        now = NOW + Duration.ofDays(2)

        assertEquals(ready, updater().shown().state.value)
    }

    @Test
    fun `a file that changed after the download is not installed`() = runBlocking {
        val updater = updater().shown()
        val file = downloads.listFiles()!!.single { it.extension == "apk" }
        file.writeBytes(apk.copyOf().also { it[7] = 99 })

        updater.hidden()

        assertEquals(0, installer.installed.size)
        assertEquals(UpdateState.None, updater.state.value)
    }

    @Test
    fun `it only follows redirections to where the versions are kept`() = runBlocking {
        for (place in listOf("http://evil.test/x", "https://github.com.evil.test/x", "https://evilgithubusercontent.com/x", "file:///x", null)) {
            elsewhere = place ?: server.url("/android/version").toString() // The last one never ends.
            assertEquals("$place", CheckResult.FAILED, updater().check())
        }
        assertTrue("${asked.size}", asked.size < 20)
    }

    @Test
    fun `leaving the settings does not stop a download halfway`() = runBlocking {
        val updater = updater()
        val screen = launch(Dispatchers.Default) { updater.check() }
        updater.state.first { it is UpdateState.Downloading }
        screen.cancelAndJoin()
        settle()

        assertEquals(ready, updater.state.value)
    }

    @Test
    fun `tapping twice installs once`() = runBlocking {
        val updater = updater().shown()
        updater.install()
        updater.install()
        settle()
        assertEquals(1, installer.installed.size)

        now += Duration.ofMinutes(1)
        updater.install()
        settle()
        assertEquals("the question may have been closed", 2, installer.installed.size)
    }

    @Test
    fun `a development build never replaces itself`() = runBlocking {
        val updater = updater(isEnabled = false).shown()

        assertEquals(CheckResult.UP_TO_DATE, updater.check())
        assertEquals(emptyList<String>(), asked)
        assertTrue(updater.isAutomatic.first())
    }

    private companion object {
        val KEY = keyOf(1)
    }
}
