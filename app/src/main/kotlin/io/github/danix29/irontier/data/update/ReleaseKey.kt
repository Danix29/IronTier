package io.github.danix29.irontier.data.update

import java.util.Base64
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPublicKeyParameters
import org.bouncycastle.crypto.params.ParametersWithContext
import org.bouncycastle.crypto.signers.MLDSASigner

/** Of an ML-DSA-65 signature. */
internal const val SIGNATURE_BYTES = 3_309

/** Knows who may publish versions. */
internal fun interface ReleaseKey {
    fun isAuthentic(manifest: ByteArray, signature: ByteArray): Boolean
}

/**
 * ML-DSA-65 (FIPS 204), on top of the RSA signature that Android demands from the APK: whoever breaks one of them still
 * needs the other.
 *
 * @param spki the public key as the PEM file has it, in one line. With anything else nothing is authentic.
 */
internal class MlDsaReleaseKey(spki: String) : ReleaseKey {
    private val key: MLDSAPublicKeyParameters? = try {
        Base64.getDecoder().decode(spki)
            .takeIf { it.size == HEADER.size + KEY_BYTES && it.copyOf(HEADER.size).contentEquals(HEADER) }
            ?.let { MLDSAPublicKeyParameters(MLDSAParameters.ml_dsa_65, it.copyOfRange(HEADER.size, it.size)) }
    } catch (_: IllegalArgumentException) {
        null
    }

    override fun isAuthentic(manifest: ByteArray, signature: ByteArray): Boolean {
        if (key == null || signature.size != SIGNATURE_BYTES) return false
        return MLDSASigner().run {
            init(false, ParametersWithContext(key, CONTEXT))
            update(manifest, 0, manifest.size)
            verifySignature(signature)
        }
    }

    private companion object {
        const val KEY_BYTES = 1_952

        /** Same as in sign-update.ps1. */
        val CONTEXT = "irontier-release-v1".encodeToByteArray()

        /** What a SubjectPublicKeyInfo of ML-DSA-65 starts with. */
        val HEADER = "308207b2300b0609608648016503040312038207a100".hexToByteArray()
    }
}
