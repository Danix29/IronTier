@file:Suppress("PackageDirectoryMismatch")

package java.security

/** Only the keys of the online mode need it, and the web app has no online mode. */
class MessageDigest private constructor() {
    fun digest(input: ByteArray): ByteArray = throw UnsupportedOperationException("no online mode here: ${input.size} bytes")

    companion object {
        @Suppress("UNUSED_PARAMETER")
        fun getInstance(algorithm: String) = MessageDigest()
    }
}
