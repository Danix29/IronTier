package io.github.danix29.irontier.data.social

import java.security.MessageDigest
import java.util.Base64
import org.bouncycastle.math.ec.rfc8032.Ed25519

/** Ed25519 key pair that signs every request. Android only has its own implementation from version 13. */
internal class Identity(private val seed: ByteArray) {
    private val publicBytes = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(seed, 0, it, 0) }

    val publicKey: String = publicBytes.toBase64Url()

    /** Derived from the public key, so nobody can claim someone else's. */
    val id: String = sha256(publicBytes).toBase64Url().take(ID_LENGTH)

    fun sign(message: ByteArray): ByteArray =
        ByteArray(Ed25519.SIGNATURE_SIZE).also { Ed25519.sign(seed, 0, message, 0, message.size, it, 0) }

    companion object {
        const val SEED_BYTES = Ed25519.SECRET_KEY_SIZE
        private const val ID_LENGTH = 22
    }
}

internal fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

internal fun ByteArray.toBase64Url(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
