package io.github.danix29.irontier.data.social

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPrivateKeyParameters
import org.bouncycastle.crypto.params.ParametersWithContext
import org.bouncycastle.crypto.params.ParametersWithRandom
import org.bouncycastle.crypto.signers.MLDSASigner
import org.bouncycastle.math.ec.rfc8032.Ed25519

/** Signs every request. How it does it is explicit, so another algorithm is one more implementation. */
internal sealed interface Identity {
    /** Of the account in the server. */
    val id: String
    val publicKey: String

    /** Value of the X-Auth-Alg header; null in the first version, which had none. */
    val algorithm: String?

    /** Starts every message, so a signature of one version never means anything in another. */
    val label: String

    fun sign(message: ByteArray): ByteArray
}

/** Ed25519 with the seed itself as private key: the first version. Android only has its own implementation from version 13. */
internal class ClassicIdentity(private val seed: ByteArray) : Identity {
    private val publicBytes = ed25519PublicKey(seed)

    override val publicKey: String = publicBytes.toBase64Url()
    override val id: String = idOf(publicBytes)
    override val algorithm: String? = null
    override val label = "irontier-v1"

    override fun sign(message: ByteArray): ByteArray = ed25519Sign(seed, message)

    /** Lets a hybrid key, and no other, take the place of this one. */
    fun handOver(hybridKey: String) = PreviousKeyDto(publicKey, sign("irontier-upgrade\n$hybridKey".encodeToByteArray()).toBase64Url())
}

/**
 * Ed25519 and ML-DSA-44 (FIPS 204) together: the server demands both signatures. Both keys come from one [root] of 32
 * bytes through HKDF, so the recovery key is as long as before, and the one of the first version is still valid.
 *
 * @param id of an account that comes from the first version. A new one derives it from the key, like before.
 */
internal class HybridIdentity(root: ByteArray, id: String? = null) : Identity {
    private val classicSeed = derive(root, "ed25519")
    private val latticeKey = MLDSAPrivateKeyParameters(MLDSAParameters.ml_dsa_44, derive(root, "ml-dsa-44"))
    private val publicBytes = ed25519PublicKey(classicSeed) + latticeKey.publicKey

    override val publicKey: String = publicBytes.toBase64Url()
    override val id: String = id ?: idOf(publicBytes)
    override val algorithm = "ed25519+mldsa44"
    override val label = "irontier-v2\n$algorithm"

    override fun sign(message: ByteArray): ByteArray {
        val signer = MLDSASigner()
        signer.init(true, ParametersWithContext(ParametersWithRandom(latticeKey, SecureRandom()), CONTEXT))
        signer.update(message, 0, message.size)
        return ed25519Sign(classicSeed, message) + signer.generateSignature()
    }

    private companion object {
        val CONTEXT = "irontier-v2".encodeToByteArray()
        val SALT = "irontier-identity-v2".encodeToByteArray()

        fun derive(root: ByteArray, algorithm: String): ByteArray = ByteArray(SEED_BYTES).also {
            HKDFBytesGenerator(SHA256Digest()).run {
                init(HKDFParameters(root, SALT, algorithm.encodeToByteArray()))
                generateBytes(it, 0, it.size)
            }
        }
    }
}

/** The same in both versions, and what the recovery key keeps. */
internal const val SEED_BYTES = 32
private const val ID_LENGTH = 22

/** Derived from the public key, so nobody can claim someone else's. */
private fun idOf(publicKey: ByteArray): String = sha256(publicKey).toBase64Url().take(ID_LENGTH)

private fun ed25519PublicKey(seed: ByteArray) = ByteArray(Ed25519.PUBLIC_KEY_SIZE).also { Ed25519.generatePublicKey(seed, 0, it, 0) }

private fun ed25519Sign(seed: ByteArray, message: ByteArray): ByteArray =
    ByteArray(Ed25519.SIGNATURE_SIZE).also { Ed25519.sign(seed, 0, message, 0, message.size, it, 0) }

internal fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)

internal fun ByteArray.toBase64Url(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)
