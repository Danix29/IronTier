package io.github.danix29.irontier.data.update

import java.util.Base64
import org.bouncycastle.crypto.params.MLDSAParameters
import org.bouncycastle.crypto.params.MLDSAPrivateKeyParameters
import org.bouncycastle.crypto.params.ParametersWithContext
import org.bouncycastle.crypto.signers.MLDSASigner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReleaseKeyTest {
    private fun resource(name: String): ByteArray = javaClass.getResourceAsStream("/update/$name")!!.readBytes()

    /** Made with scripts/sign-update.ps1, which uses OpenSSL, and a key that was thrown away. */
    @Test
    fun `it accepts what the release script signs`() {
        val key = MlDsaReleaseKey(resource("key.pub.pem").decodeToString().lines().filterNot { it.startsWith("-") }.joinToString(""))
        val (manifest, signature) = resource("irontier.json") to resource("irontier.json.sig")

        assertEquals(SIGNATURE_BYTES, signature.size)
        assertTrue(key.isAuthentic(manifest, signature))
        assertFalse(key.isAuthentic(manifest + ' '.code.toByte(), signature))
    }

    @Test
    fun `without a key, or with one of another kind, nothing is authentic`() {
        val (manifest, own) = "{}" to keyOf(1)
        assertTrue(MlDsaReleaseKey(own.spki()).isAuthentic(manifest.encodeToByteArray(), signed(manifest)))
        for (key in listOf("", "not base64!", own.spki().drop(4), own.spki().replaceRange(4, 8, "AAAA"))) {
            assertFalse(MlDsaReleaseKey(key).isAuthentic(manifest.encodeToByteArray(), signed(manifest)), key.take(20))
        }
    }
}

internal fun keyOf(seed: Int) = MLDSAPrivateKeyParameters(MLDSAParameters.ml_dsa_65, ByteArray(32) { seed.toByte() })

/** Header of a SubjectPublicKeyInfo with an ML-DSA-65 key: RFC 9881. */
internal fun MLDSAPrivateKeyParameters.spki(): String =
    Base64.getEncoder().encodeToString("308207b2300b0609608648016503040312038207a100".hexToByteArray() + publicKey)

internal fun signed(manifest: String, key: MLDSAPrivateKeyParameters = keyOf(1), context: String = "irontier-release-v1"): ByteArray =
    MLDSASigner().run {
        init(true, ParametersWithContext(key, context.encodeToByteArray()))
        manifest.encodeToByteArray().let { update(it, 0, it.size) }
        generateSignature()
    }
