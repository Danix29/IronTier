package io.github.danix29.irontier.domain.social

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CodesTest {
    @ParameterizedTest
    @ValueSource(strings = ["IRON-7K9P", " iron-7k9p ", "7k9p", "IRON7K9P", "iron 7k9p", "irontier://friend/IRON-7K9P", "IRONTIER://FRIEND/IRON-7K9P"])
    fun `a friend code is read however it is typed or scanned`(text: String) {
        assertEquals("IRON-7K9P", FriendCode.parse(text)?.value)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "IRON-", "IRON-7K9", "IRON-7K9PP", "IRON-7K9O", "IRON-7K1P", "irontier://room/7K9PAB", "https://example.com/7K9P"])
    fun `anything else is not a friend code`(text: String) {
        assertNull(FriendCode.parse(text))
    }

    @ParameterizedTest
    @ValueSource(strings = ["H7K2MX", "h7k2mx ", "irontier://room/H7K2MX", "IRONTIER://Room/h7k2mx"])
    fun `a room code is read however it is typed or scanned`(text: String) {
        assertEquals("H7K2MX", RoomCode.parse(text)?.value)
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "H7K2M", "H7K2MXX", "H7K2M0", "IRON-7K9P", "irontier://friend/IRON-7K9P"])
    fun `anything else is not a room code`(text: String) {
        assertNull(RoomCode.parse(text))
    }

    @Test
    fun `codes survive a trip through their QR`() {
        val friend = FriendCode("IRON-7K9P")
        val room = RoomCode("H7K2MX")

        assertEquals(friend, FriendCode.parse(friend.link))
        assertEquals(room, RoomCode.parse(room.link))
    }

    @Test
    fun `malformed codes cannot be built`() {
        assertThrows<IllegalArgumentException> { FriendCode("7K9P") }
        assertThrows<IllegalArgumentException> { RoomCode("h7k2mx") }
    }
}
