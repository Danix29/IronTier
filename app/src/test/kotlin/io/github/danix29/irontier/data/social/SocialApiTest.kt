package io.github.danix29.irontier.data.social

import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.data.social.FakeBackend.Companion.error
import io.github.danix29.irontier.data.social.FakeBackend.Companion.json
import io.github.danix29.irontier.domain.social.SocialError
import java.util.Base64
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import okhttp3.OkHttpClient
import okio.Buffer
import okio.GzipSink
import okio.buffer
import org.bouncycastle.math.ec.rfc8032.Ed25519
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SocialApiTest {
    private val backend = FakeBackend()
    private val api = SocialApi(OkHttpClient(), backend.server.url("/"), CLOCK)
    private val identity = ClassicIdentity(ByteArray(32) { it.toByte() })

    @After
    fun close() = backend.server.close()

    @Test
    fun `every request is signed over method, path, query, time and body`() = runTest {
        api.send(identity, "POST", "/v1/friends?x=1", FriendRequestDto.serializer(), FriendRequestDto("IRON-7K9P"))

        val request = backend.requests.single()
        val (id, time, signature) = request.headers["Authorization"]!!.removePrefix("IronTier ").split(".")
        assertEquals(identity.id, id)
        assertEquals(NOW.toEpochMilli().toString(), time)
        assertEquals("""{"code":"IRON-7K9P"}""", request.body!!.utf8())
        val message = "irontier-v1\nPOST\n/v1/friends?x=1\n$time\n${request.body!!.sha256().hex()}".encodeToByteArray()
        val publicKey = Base64.getUrlDecoder().decode(identity.publicKey)
        assertTrue(Ed25519.verify(Base64.getUrlDecoder().decode(signature), 0, publicKey, 0, message, 0, message.size))
    }

    @Test
    fun `a hybrid identity says how it signs and uses the id of the account`() = runTest {
        val hybrid = HybridIdentity(ByteArray(32) { it.toByte() }, id = "a".repeat(22))

        api.send(hybrid, "POST", "/v1/rooms")

        val request = backend.requests.single()
        assertEquals("ed25519+mldsa44", request.headers["X-Auth-Alg"])
        val (id, time, signature) = request.headers["Authorization"]!!.removePrefix("IronTier ").split(".")
        assertEquals("a".repeat(22), id)
        assertEquals(3_312, signature.length)
        val message = "irontier-v2\ned25519+mldsa44\nPOST\n/v1/rooms\n$time\n${Buffer().sha256().hex()}"
        assertTrue(isSignedBy(hybrid.publicKey, signature, message))
    }

    @Test
    fun `the first version does not name its algorithm, as always`() = runTest {
        api.get(identity, "/v1/feed")

        assertEquals(null, backend.requests.single().headers["X-Auth-Alg"])
    }

    @Test
    fun `an unchanged answer is recognized by its tag`() = runTest {
        backend.answers[FakeBackend.FEED] = {
            if (it.headers["If-None-Match"] == "W/\"1\"") json("", 304) else json("{}", etag = "W/\"1\"")
        }

        val first = api.get(identity, "/v1/feed")
        val second = api.get(identity, "/v1/feed", first.etag)

        assertFalse(first.isUnchanged)
        assertTrue(second.isUnchanged)
        assertEquals("W/\"1\"", second.etag)
    }

    @Test
    fun `answers travel compressed`() = runTest {
        val body = Buffer().also { sink -> GzipSink(sink).buffer().use { it.writeUtf8("hola") } }
        backend.answers[FakeBackend.FEED] = { MockResponse.Builder().addHeader("Content-Encoding", "gzip").body(body).build() }

        assertArrayEquals("hola".encodeToByteArray(), api.get(identity, "/v1/feed").body)
        assertEquals("gzip", backend.requests.single().headers["Accept-Encoding"])
    }

    @Test
    fun `a phone with a wrong clock learns the time of the server`() = runTest {
        val serverTime = NOW.toEpochMilli() + 3_600_000
        backend.answers[FakeBackend.FEED] = {
            if (it.headers["Authorization"]!!.contains(".$serverTime.")) json("{}")
            else json("""{"error":"clock_skew","now":$serverTime}""", 401)
        }

        api.get(identity, "/v1/feed")
        api.get(identity, "/v1/feed")

        assertEquals("only the first one is repeated", 3, backend.requests.size)
    }

    @Test
    fun `refusals become errors that the app can explain`() = runTest {
        val expected = mapOf(
            error(401, "unauthorized") to SocialError.IDENTITY_LOST,
            error(429, "too_many_requests") to SocialError.TOO_MANY_REQUESTS,
            error(404, "unknown_code") to SocialError.UNKNOWN_CODE,
            error(400, "invalid_request") to SocialError.REJECTED,
            error(401, "identity_upgraded") to SocialError.UNAVAILABLE,
            error(500, "internal") to SocialError.UNAVAILABLE,
            json("<html>error code: 1027</html>", 429) to SocialError.UNAVAILABLE,
            json("", 302) to SocialError.UNAVAILABLE,
        )
        for ((answer, failure) in expected) {
            backend.answers[FakeBackend.FEED] = { answer }
            assertEquals(failure, failureOf { api.get(identity, "/v1/feed") })
        }
    }

    @Test
    fun `without connection it says so`() = runTest {
        backend.server.close()

        assertEquals(SocialError.OFFLINE, failureOf { api.get(identity, "/v1/feed") })
    }

    @Test
    fun `an endless answer is cut`() = runTest {
        backend.answers[FakeBackend.FEED] = { json("a".repeat(2_000_000)) }

        assertEquals(SocialError.OFFLINE, failureOf { api.get(identity, "/v1/feed") })
    }
}
