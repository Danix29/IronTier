package io.github.danix29.irontier.domain.social

private const val SCHEME = "irontier://"

/** No I, O, 0 or 1, so a code can be dictated without mistakes. The backend draws from the same set. */
private const val SYMBOL = "[2-9A-HJ-NP-Z]"

/** Some readers and keyboards change the case of a link. */
private fun String.withoutLink(prefix: String): String = trim().uppercase().removePrefix(prefix.uppercase())

/** Identifies a user to their friends. It grants nothing by itself: requests must be accepted. */
@JvmInline
value class FriendCode(val value: String) {
    init {
        require(FORMAT.matches(value)) { "malformed friend code" }
    }

    /** Content of the QR. */
    val link: String get() = LINK_PREFIX + value

    companion object {
        private const val PREFIX = "IRON"
        private const val LINK_PREFIX = "${SCHEME}friend/"
        private val FORMAT = Regex("$PREFIX-$SYMBOL{4}")
        private val LOOSE = Regex("(?:$PREFIX[- ]?)?($SYMBOL{4})")

        /** Reads what a person types or a QR contains; null when it is not a friend code. */
        fun parse(text: String): FriendCode? =
            LOOSE.matchEntire(text.withoutLink(LINK_PREFIX))?.let { FriendCode("$PREFIX-${it.groupValues[1]}") }
    }
}

/** Opens a live room while it exists. */
@JvmInline
value class RoomCode(val value: String) {
    init {
        require(FORMAT.matches(value)) { "malformed room code" }
    }

    /** Content of the QR. */
    val link: String get() = LINK_PREFIX + value

    companion object {
        private const val LINK_PREFIX = "${SCHEME}room/"
        private val FORMAT = Regex("$SYMBOL{6}")

        fun parse(text: String): RoomCode? =
            text.withoutLink(LINK_PREFIX).takeIf(FORMAT::matches)?.let(::RoomCode)
    }
}
