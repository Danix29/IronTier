package io.github.danix29.irontier.domain.social

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecoveryKeyTest {
    private val seed = ByteArray(32) { (it * 7 + 3).toByte() }

    @Test
    fun `it can be written down and read back`() {
        val text = RecoveryKey(seed).text

        assertTrue(Regex("([A-Z2-7]{4}-){13}[A-Z2-7]{4}").matches(text), text)
        assertArrayEquals(seed, RecoveryKey.parse(text)!!.seed)
    }

    @Test
    fun `spaces, lines and lower case do not matter`() {
        val text = RecoveryKey(seed).text.lowercase().replace("-", " ").chunked(30).joinToString("\n")

        assertArrayEquals(seed, RecoveryKey.parse(text)!!.seed)
    }

    @Test
    fun `a typing mistake is detected instead of creating another identity`() {
        val text = RecoveryKey(seed).text
        for (index in text.indices.filter { text[it] != '-' }) {
            val wrong = if (text[index] == 'A') 'B' else 'A'
            assertNull(RecoveryKey.parse(text.replaceRange(index, index + 1, wrong.toString())), "position $index")
        }
    }

    @Test
    fun `anything else is not a key`() {
        listOf("", "hola", "A".repeat(55), "A".repeat(57), "1".repeat(56)).forEach { assertNull(RecoveryKey.parse(it), it) }
        assertThrows(IllegalArgumentException::class.java) { RecoveryKey(ByteArray(31)) }
    }

    @Test
    fun `it is never printed by accident`() {
        val key = RecoveryKey(seed)

        assertFalse(key.toString().contains(key.text.take(4)))
        assertEquals("RecoveryKey(hidden)", key.toString())
    }
}
