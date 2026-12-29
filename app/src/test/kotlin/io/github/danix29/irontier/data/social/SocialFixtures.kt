package io.github.danix29.irontier.data.social

import io.github.danix29.irontier.data.NOW
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import java.security.GeneralSecurityException
import java.time.Clock
import java.time.ZoneOffset
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPublicKeyParameters
import org.bouncycastle.crypto.params.ParametersWithContext
import org.bouncycastle.crypto.signers.MLDSASigner
import org.bouncycastle.math.ec.rfc8032.Ed25519

internal val CLOCK: Clock = Clock.fixed(NOW, ZoneOffset.UTC)

/** Not secret, but enough to notice a seed stored without encrypting. */
internal class FakeSeedCipher : SeedCipher {
    var isKeyLost = false

    override fun encrypt(seed: ByteArray) = flip(seed)
    override fun decrypt(sealed: ByteArray) = if (isKeyLost) throw GeneralSecurityException() else flip(sealed)
    override fun forget() {
        isKeyLost = true
    }

    private fun flip(bytes: ByteArray) = ByteArray(bytes.size) { (bytes[it].toInt() xor 0x5A).toByte() }
}

/** Answers like the real server, or as each test says. */
internal class FakeBackend : Dispatcher() {
    val server = MockWebServer().also {
        it.dispatcher = this
        it.start()
    }
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    val answers = mutableMapOf<String, (RecordedRequest) -> MockResponse>()

    val calls: List<String> get() = requests.map { "${it.method} ${it.target}" }

    fun bodyOf(call: String): String = requests.last { "${it.method} ${it.target}" == call }.body!!.utf8()

    override fun dispatch(request: RecordedRequest): MockResponse {
        requests += request
        val call = "${request.method} ${request.target}"
        return (answers[call] ?: DEFAULTS[call])?.invoke(request) ?: json("", 204)
    }

    companion object {
        const val FRIENDS = "GET /v1/friends"
        const val FEED = "GET /v1/feed"
        const val REGISTER = "POST /v1/users"
        const val SESSION = "POST /v1/sessions"
        const val SETTINGS = "PUT /v1/me"
        const val PRIVATE = """{"hideBodyWeight":true,"hideLocation":true,"sharePhotos":false,"invisible":false}"""
        const val SUMMARY = "PUT /v1/me/summary"

        fun json(body: String, code: Int = 200, etag: String? = null): MockResponse =
            MockResponse.Builder().code(code).body(body).apply { if (etag != null) addHeader("ETag", etag) }.build()

        fun error(code: Int, error: String) = json("""{"error":"$error"}""", code)

        private val DEFAULTS: Map<String, (RecordedRequest) -> MockResponse> = mapOf(
            REGISTER to { request ->
                val id = request.headers["Authorization"]!!.removePrefix("IronTier ").substringBefore('.')
                json("""{"id":"$id","friendCode":"IRON-7K9P","name":"Dani","privacy":$PRIVATE}""", 201)
            },
            FRIENDS to { json("""{"friends":[],"incoming":[],"outgoing":[]}""", etag = "W/\"a\"") },
            FEED to { json("""{"sessions":[]}""", etag = "W/\"b\"") },
        )
    }
}

internal fun String.fromBase64Url(): ByteArray = Base64.getUrlDecoder().decode(this)

/** Whether both halves of a hybrid signature are valid, as the server requires. */
internal fun isSignedBy(publicKey: String, signature: String, message: String): Boolean {
    val (key, bytes, content) = Triple(publicKey.fromBase64Url(), signature.fromBase64Url(), message.encodeToByteArray())
    val lattice = MLDSASigner().apply {
        val parameters = MLDSAPublicKeyParameters(MLDSAParameters.ml_dsa_44, key.copyOfRange(32, key.size))
        init(false, ParametersWithContext(parameters, "irontier-v2".encodeToByteArray()))
        update(content, 0, content.size)
    }
    return Ed25519.verify(bytes, 0, key, 0, content, 0, content.size) && lattice.verifySignature(bytes.copyOfRange(64, bytes.size))
}

internal suspend fun failureOf(action: suspend () -> Unit): SocialError? = try {
    action()
    null
} catch (error: SocialException) {
    error.error
}

/** Waits in real time: the network does not follow the virtual clock of the tests. */
internal suspend fun <T> Flow<T>.await(condition: (T) -> Boolean): T =
    withContext(Dispatchers.Default) { withTimeout(10_000) { first(condition) } }
