package io.github.danix29.irontier.data.social

import android.util.Log
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import java.io.IOException
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.coroutines.executeAsync

internal val SocialJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** @property isUnchanged the server confirmed that the stored copy is still valid and sent no content. */
internal class ApiResponse(val isUnchanged: Boolean, val etag: String?, val body: ByteArray)

/** Signed requests to the backend. Compression is negotiated by OkHttp. */
@Singleton
internal class SocialApi @Inject constructor(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl,
    private val clock: Clock,
) {
    /** Phones with a wrong clock would be rejected, so the server's is used after the first refusal. */
    @Volatile
    private var clockOffsetMillis = 0L

    suspend fun get(identity: Identity, path: String, etag: String? = null): ApiResponse =
        send(identity, "GET", path, body = null, etag)

    suspend fun send(identity: Identity, method: String, path: String): ApiResponse =
        send(identity, method, path, if (method == "DELETE") null else ByteArray(0).toRequestBody(), etag = null)

    suspend fun <T> send(
        identity: Identity,
        method: String,
        path: String,
        serializer: SerializationStrategy<T>,
        value: T,
    ): ApiResponse {
        val bytes = SocialJson.encodeToString(serializer, value).encodeToByteArray()
        return send(identity, method, path, bytes.toRequestBody(JSON), etag = null)
    }

    suspend fun send(identity: Identity, method: String, path: String, webp: ByteArray): ApiResponse =
        send(identity, method, path, webp.toRequestBody(WEBP), etag = null)

    /** Creates the account of a key or finds the one it has. */
    suspend fun register(key: HybridIdentity, registration: RegistrationDto): AccountDto =
        decodeOrThrow(AccountDto.serializer(), send(key, "POST", "/v1/users", RegistrationDto.serializer(), registration).body)

    /** The opening of a WebSocket is a signed GET like any other. */
    suspend fun signed(
        identity: Identity,
        method: String,
        path: String,
        body: RequestBody? = null,
        etag: String? = null,
    ): Request = withContext(Dispatchers.Default) {
        val url = checkNotNull(baseUrl.resolve(path)) { "invalid path" }
        val target = url.encodedPath + url.encodedQuery?.let { "?$it" }.orEmpty()
        val time = clock.millis() + clockOffsetMillis
        val digest = sha256(body?.let { okio.Buffer().also(it::writeTo).readByteArray() } ?: ByteArray(0)).toHexString()
        val signature = identity.sign("${identity.label}\n$method\n$target\n$time\n$digest".encodeToByteArray())
        Request.Builder()
            .url(url)
            .method(method, body)
            .header("Authorization", "IronTier ${identity.id}.$time.${signature.toBase64Url()}")
            .apply {
                identity.algorithm?.let { header("X-Auth-Alg", it) }
                if (etag != null) header("If-None-Match", etag)
            }
            .build()
    }

    /**
     * Whether signing the request again would solve the refusal: with the time of the server, which this learns, or
     * because the network layer repeated by itself a request whose answer was lost.
     */
    fun isWorthRepeating(refusal: ByteArray): Boolean {
        val error = refusal.toError() ?: return false
        if (error.error == "clock_skew" && error.now != null) clockOffsetMillis = error.now - clock.millis()
        return error.error == "replayed" || (error.error == "clock_skew" && error.now != null)
    }

    fun errorOf(status: Int, body: ByteArray): SocialException {
        val code = body.toError()?.error
        Log.w(TAG, "request refused: $status $code")
        return SocialException(
            when (code) {
                "unauthorized" -> SocialError.IDENTITY_LOST
                // The next sync finds out that the new key was accepted.
                "identity_upgraded" -> SocialError.UNAVAILABLE
                "too_many_requests" -> SocialError.TOO_MANY_REQUESTS
                "own_code" -> SocialError.OWN_CODE
                "unknown_code" -> SocialError.UNKNOWN_CODE
                "too_many_friends" -> SocialError.TOO_MANY_FRIENDS
                "too_many_requests_pending" -> SocialError.REQUESTS_FULL
                "invisible" -> SocialError.INVISIBLE
                "not_found" -> SocialError.NOT_FOUND
                "room_full" -> SocialError.ROOM_FULL
                // Beyond the free quota Cloudflare answers by itself, without our JSON.
                else -> if (code == null || status >= 500) SocialError.UNAVAILABLE else SocialError.REJECTED
            },
        )
    }

    private suspend fun send(identity: Identity, method: String, path: String, body: RequestBody?, etag: String?): ApiResponse =
        try {
            var result = exchange(signed(identity, method, path, body, etag))
            if (result.status == 401 && isWorthRepeating(result.body)) result = exchange(signed(identity, method, path, body, etag))
            when (result.status) {
                in 200..299 -> ApiResponse(isUnchanged = false, result.etag, result.body)
                304 -> ApiResponse(isUnchanged = true, etag, ByteArray(0))
                else -> throw errorOf(result.status, result.body)
            }
        } catch (error: IOException) {
            throw SocialException(SocialError.OFFLINE, error)
        }

    private class Exchange(val status: Int, val etag: String?, val body: ByteArray)

    private suspend fun exchange(request: Request): Exchange = client.newCall(request).executeAsync().use { response ->
        withContext(Dispatchers.IO) { Exchange(response.code, response.header("ETag"), response.limitedBytes()) }
    }

    private fun ByteArray.toError(): ErrorDto? = try {
        SocialJson.decodeFromString(ErrorDto.serializer(), decodeToString())
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        const val TAG = "SocialApi"
        val JSON: MediaType = "application/json".toMediaType()
        val WEBP: MediaType = "image/webp".toMediaType()
    }
}

private const val MAX_RESPONSE_BYTES = 1L shl 20

/** The server never sends more; anything longer is not worth the memory. */
internal fun Response.limitedBytes(): ByteArray {
    val source = body.source()
    if (source.request(MAX_RESPONSE_BYTES + 1)) throw IOException("response too large")
    return source.buffer.readByteArray()
}

/** Content the app does not understand counts as a failure of the server, never as a crash. */
internal fun <T> decodeOrThrow(strategy: DeserializationStrategy<T>, body: ByteArray): T = try {
    SocialJson.decodeFromString(strategy, body.decodeToString())
} catch (error: SerializationException) {
    throw SocialException(SocialError.UNAVAILABLE, error)
} catch (error: IllegalArgumentException) {
    throw SocialException(SocialError.UNAVAILABLE, error)
}
