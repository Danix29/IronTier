package io.github.danix29.irontier.presentation.motion

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TiltTest {
    private val tilt = Tilt()

    @Test
    fun `however the phone is held, that is the starting point`() {
        assertNull(tilt.read(1f, 7f, 6.8f))
        assertNull(tilt.read(1f, 7f, 6.8f))
    }

    @Test
    fun `the trembling of a hand does not move the light`() {
        tilt.read(0f, 7f, 7f)
        repeat(50) { assertNull(tilt.read(if (it % 2 == 0) 0.3f else -0.3f, 7f, 7f)) }
    }

    @Test
    fun `tilting to one side takes the light to the other`() {
        tilt.read(0f, 7f, 7f)
        assertTrue(tilt.read(3f, 7f, 6f)!!.x < 0.4f)
        assertTrue(tilt.read(-3f, 7f, 6f)!!.x > 0.6f)
    }

    @Test
    fun `a falling phone is ignored`() {
        tilt.read(0f, 7f, 7f)
        assertNull(tilt.read(0.5f, 0f, 0f))
    }
}
