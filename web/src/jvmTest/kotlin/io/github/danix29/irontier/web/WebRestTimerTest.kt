package io.github.danix29.irontier.web

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class WebRestTimerTest {
    private val now = Instant.parse("2026-12-28T18:00:00Z")
    private val timer = WebRestTimer(Clock.fixed(now, ZoneOffset.UTC))

    @Test
    fun `moves the end of the rest and never before now`() = runTest {
        timer.start(Duration.ofSeconds(90))
        timer.extend(Duration.ofSeconds(15))
        assertEquals(now.plusSeconds(105), timer.rest.value!!.endsAt)
        assertEquals(Duration.ofSeconds(105), timer.rest.value!!.total)
        timer.extend(Duration.ofSeconds(-105))
        assertNull(timer.rest.value)
    }

    @Test
    fun `nothing to extend without a rest or after it`() = runTest {
        timer.extend(Duration.ofSeconds(15))
        assertNull(timer.rest.value)
        val over = WebRestTimer(Clock.fixed(now.plusSeconds(200), ZoneOffset.UTC))
        over.start(Duration.ZERO)
        assertNull(over.rest.value)
    }
}
