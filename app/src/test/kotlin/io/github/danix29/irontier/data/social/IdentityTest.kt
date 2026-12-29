package io.github.danix29.irontier.data.social

import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.bouncycastle.math.ec.rfc8032.Ed25519
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IdentityTest {
    private val identity = ClassicIdentity("9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60".hexToByteArray())

    @Test
    fun `it follows the first test vector of RFC 8032`() {
        val publicKey = "d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a"
        val signature = "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"

        assertEquals(publicKey.hexToByteArray().toBase64Url(), identity.publicKey)
        assertEquals(signature, identity.sign(ByteArray(0)).toHexString())
    }

    @Test
    fun `the id has the shape the server expects`() {
        assertTrue(Regex("[A-Za-z0-9_-]{22}").matches(identity.id))
        assertTrue(Regex("[A-Za-z0-9_-]{43}").matches(identity.publicKey))
        assertEquals(32, Ed25519.SECRET_KEY_SIZE)
    }

    private val vectors = Json.decodeFromString<Vectors>(File("../backend/test/vectors/identity-v2.json").readText())
    private val hybrid = HybridIdentity(vectors.root.fromBase64Url())

    @Test
    fun `both sides derive the same keys from the same root`() {
        assertEquals(vectors.classicPublicKey, ClassicIdentity(vectors.root.fromBase64Url()).publicKey)
        assertEquals(vectors.hybridPublicKey, hybrid.publicKey)
        assertEquals(vectors.hybridId, hybrid.id)
        assertEquals(1_792, hybrid.publicKey.length)
    }

    @Test
    fun `what the test client of the server signs is valid here`() {
        val signature = vectors.signature.getValue("typescript")

        assertTrue(isSignedBy(vectors.hybridPublicKey, signature, vectors.message))
        assertFalse(isSignedBy(vectors.hybridPublicKey, signature, vectors.message + " "))
    }

    /** The server checks this one, so it must be what the app signs today. */
    @Test
    fun `the signature of the app that the server checks is still valid`() {
        assertTrue(isSignedBy(hybrid.publicKey, vectors.signature.getValue("kotlin"), vectors.message))
        assertTrue(isSignedBy(hybrid.publicKey, hybrid.sign(vectors.message.encodeToByteArray()).toBase64Url(), vectors.message))
        assertEquals(vectors.handOver, ClassicIdentity(vectors.root.fromBase64Url()).handOver(hybrid.publicKey).signature)
    }

    @Test
    fun `the lattice half is different every time, which protects the key from faults`() {
        val message = ByteArray(0)
        assertFalse(hybrid.sign(message).contentEquals(hybrid.sign(message)))
    }

    @Test
    fun `each algorithm and version has its own key, so breaking one says nothing about another`() {
        val classicHalf = hybrid.publicKey.fromBase64Url().copyOf(32)

        assertFalse(classicHalf.contentEquals(ClassicIdentity(vectors.root.fromBase64Url()).publicKey.fromBase64Url()))
    }
}

/** Shared with backend/test/vectors.test.ts. */
@Serializable
private class Vectors(
    val root: String,
    val classicPublicKey: String,
    val hybridPublicKey: String,
    val hybridId: String,
    val message: String,
    val handOver: String,
    val signature: Map<String, String>,
)
