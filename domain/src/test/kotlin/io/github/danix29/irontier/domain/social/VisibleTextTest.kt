package io.github.danix29.irontier.domain.social

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VisibleTextTest {
    @Test
    fun `names lose what nobody sees and what does not fit`() {
        assertEquals("Dani", visibleName("  Da\u200Bni\n "))
        assertEquals("x".repeat(24), visibleName("x".repeat(30)))
        assertEquals("José Ñ", visibleName("José Ñ"))
    }

    @Test
    fun `a name without anything visible is empty`() {
        listOf("", "   ", "\u200B", " \u202E\u2060\t").forEach { assertEquals("", visibleName(it)) }
    }
}
