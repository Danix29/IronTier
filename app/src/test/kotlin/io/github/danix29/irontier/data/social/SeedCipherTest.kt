package io.github.danix29.irontier.data.social

import java.security.GeneralSecurityException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class SeedCipherTest {
    @Test
    fun `a damaged seed is a lost identity, which the app explains, and not a crash`() {
        listOf(0, 4, 27).forEach { size ->
            val error = assertThrows(GeneralSecurityException::class.java) { KeystoreSeedCipher().decrypt(ByteArray(size)) }
            assertEquals("damaged seed", error.message)
        }
    }
}
