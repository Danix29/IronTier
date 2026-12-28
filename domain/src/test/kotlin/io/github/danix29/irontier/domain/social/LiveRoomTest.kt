package io.github.danix29.irontier.domain.social

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LiveRoomTest {
    private val set = LiveSet("bench_press", weightKg = 80.0, amount = 8, rir = 2, isRecord = false)
    private val room = LiveRoom().after(LiveEvent.Present(mapOf("a" to "Ana", "b" to "Luis")))

    @Test
    fun `starts empty and takes everyone already inside`() {
        assertEquals(emptyList<LiveMember>(), LiveRoom().members)
        assertEquals(listOf("Ana", "Luis"), room.members.map { it.name })
    }

    @Test
    fun `people come and go`() {
        assertEquals(listOf("a", "b", "c"), room.after(LiveEvent.Joined("c", "Eva")).members.map { it.id })
        assertEquals(listOf("b"), room.after(LiveEvent.Left("a")).members.map { it.id })
    }

    @Test
    fun `coming back after losing the connection does not duplicate anyone`() {
        val back = room.after(LiveEvent.SetDone("a", set)).after(LiveEvent.Joined("a", "Ana"))

        assertEquals(2, back.members.size)
        assertEquals(set, back.members.first { it.id == "a" }.lastSet)
    }

    @Test
    fun `reconnecting keeps the last set of those who stay`() {
        val room = room.after(LiveEvent.SetDone("a", set)).after(LiveEvent.Present(mapOf("a" to "Ana", "c" to "Eva")))

        assertEquals(listOf("a", "c"), room.members.map { it.id })
        assertEquals(set, room.members.first().lastSet)
    }

    @Test
    fun `each member shows their latest set and how many they have done`() {
        val after = room.after(LiveEvent.SetDone("a", set)).after(LiveEvent.SetDone("a", set.copy(amount = 7)))

        val ana = after.members.first { it.id == "a" }
        assertEquals(7, ana.lastSet!!.amount)
        assertEquals(2, ana.sets)
        assertNull(after.members.first { it.id == "b" }.lastSet)
    }

    @Test
    fun `events from strangers change nothing`() {
        assertEquals(room, room.after(LiveEvent.SetDone("x", set)))
        assertEquals(room, room.after(LiveEvent.Rest("x", 90)))
        assertEquals(room, room.after(LiveEvent.Left("x")))
    }

    @Test
    fun `a rest pulse does not change who is in the room`() {
        assertEquals(room, room.after(LiveEvent.Rest("a", 90)))
    }
}
