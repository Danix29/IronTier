package io.github.danix29.irontier.data.update

import io.github.danix29.irontier.domain.update.AppVersion
import java.io.File
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.coroutines.executeAsync
import okio.HashingSource
import okio.buffer
import okio.sink

/** More than twice what it takes. It is downloaded with mobile data too, so update-files.ps1 has the same limit. */
private const val MAX_APK_BYTES = 10L * 1024 * 1024
private const val MAX_REDIRECTIONS = 4
private const val MAX_MANIFEST_BYTES = 4L * 1024
private val VERSION_NAME = Regex("[0-9][0-9.]{0,19}")
private val SHA256 = Regex("[0-9a-f]{64}")
private val ReleaseJson = Json { ignoreUnknownKeys = true }

/** What release.ps1 publishes next to the APK, as irontier.json. */
@Serializable
internal data class Release(val versionCode: Int, val versionName: String, val bytes: Long, val sha256: String) {
    init {
        require(VERSION_NAME.matches(versionName) && bytes in 1..MAX_APK_BYTES && SHA256.matches(sha256)) { "invalid release" }
    }

    val version get() = AppVersion(versionCode, versionName)

    companion object {
        /** @throws IllegalArgumentException when it is not a release. */
        fun decode(text: String): Release = ReleaseJson.decodeFromString(serializer(), text)
    }
}

/** Exactly as published, because the signature covers its bytes. */
internal class Manifest(val bytes: ByteArray) {
    /** @throws IllegalArgumentException when it is not a release. */
    val release: Release = Release.decode(bytes.decodeToString())
}

/**
 * The latest version published, through links of the backend that redirect to wherever it is kept. Nothing in these
 * requests says who the user is.
 */
internal class ReleaseSource(client: OkHttpClient, private val baseUrl: HttpUrl) {
    private val client = client.newBuilder()
        .followRedirects(false)
        .callTimeout(Duration.ofMinutes(3))
        .build()

    /** Null when nothing has been published. */
    suspend fun latest(): Manifest? = get("android/version") { response ->
        if (response.code == 404) return@get null
        val source = response.successfulBody().source()
        if (source.request(MAX_MANIFEST_BYTES + 1)) throw IOException("the manifest is too long")
        try {
            Manifest(source.readByteArray())
        } catch (error: IllegalArgumentException) { // Also covers SerializationException.
            throw IOException("invalid manifest", error)
        }
    }

    /** Apart from the manifest: with it inside, the versions that do not know it would find the manifest too long. */
    suspend fun signature(): ByteArray = get("android/signature") { response ->
        val source = response.successfulBody().source()
        if (source.request(SIGNATURE_BYTES + 1L)) throw IOException("the signature is too long")
        source.readByteArray()
    }

    /**
     * Leaves [target] whole or not at all. Who signed the APK is checked later: this only makes sure that it is the one
     * of the manifest.
     */
    suspend fun download(release: Release, target: File) = get("android") { response ->
        val partial = File(target.path + ".part")
        try {
            val hashing = HashingSource.sha256(response.successfulBody().source())
            val written = partial.sink().buffer().use { file ->
                hashing.buffer().let { source ->
                    // One byte more than announced is enough to know that it is another file.
                    var total = 0L
                    while (total <= release.bytes) {
                        val count = source.read(file.buffer, minOf(DEFAULT_BUFFER_SIZE.toLong(), release.bytes + 1 - total))
                        if (count <= 0) break
                        total += count
                        file.emitCompleteSegments()
                    }
                    total
                }
            }
            if (written != release.bytes || hashing.hash.hex() != release.sha256) throw IOException("the download is damaged")
            if (!partial.renameTo(target)) throw IOException("the download could not be renamed")
        } finally {
            partial.delete()
        }
    }

    private suspend fun <T> get(path: String, read: (Response) -> T): T {
        var url = checkNotNull(baseUrl.resolve(path))
        repeat(MAX_REDIRECTIONS + 1) {
            client.newCall(Request.Builder().url(url).build()).executeAsync().use { response ->
                if (!response.isRedirect) return withContext(Dispatchers.IO) { read(response) }
                url = response.header("Location")?.let(url::resolve)?.takeIf(::isTrusted) ?: throw IOException("unexpected redirection")
            }
        }
        throw IOException("too many redirections")
    }

    /** The backend and where GitHub keeps the files. */
    private fun isTrusted(url: HttpUrl): Boolean = when {
        url.host == baseUrl.host -> url.scheme == baseUrl.scheme
        else -> url.isHttps && (url.host == "github.com" || url.host.endsWith(".githubusercontent.com"))
    }

    private fun Response.successfulBody() = if (isSuccessful) body else throw IOException("answered $code")
}
