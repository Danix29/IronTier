package io.github.danix29.irontier.data.social

import org.bouncycastle.math.ec.rfc8032.Ed25519
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IdentityTest {
    private val identity = Identity("9d61b19deffd5a60ba844af492ec2cc44449c5697b326919703bac031cae7f60".hexToByteArray())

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
}
