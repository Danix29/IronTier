package io.github.danix29.irontier.domain.social

import java.security.MessageDigest

/**
 * The secret behind an online identity, in a form that can be written on paper. Whoever has it is the user, so it is
 * only shown on request and never sent anywhere.
 */
class RecoveryKey(val seed: ByteArray) {
    init {
        require(seed.size == SEED_BYTES) { "a seed has $SEED_BYTES bytes" }
    }

    /** 14 groups of 4 symbols. The last bytes are a checksum. */
    val text: String
        get() = encode(seed + checksum(seed)).chunked(GROUP).joinToString("-")

    override fun toString(): String = "RecoveryKey(hidden)"

    companion object {
        private const val SEED_BYTES = 32
        private const val CHECKSUM_BYTES = 3
        private const val GROUP = 4
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        private const val BITS_PER_SYMBOL = 5
        private const val SYMBOLS = (SEED_BYTES + CHECKSUM_BYTES) * 8 / BITS_PER_SYMBOL

        /** Null when it is incomplete or has a mistake. */
        fun parse(text: String): RecoveryKey? {
            val symbols = text.filterNot { it.isWhitespace() || it == '-' }.uppercase()
            if (symbols.length != SYMBOLS || symbols.any { it !in ALPHABET }) return null
            val bytes = decode(symbols)
            val seed = bytes.copyOf(SEED_BYTES)
            val isIntact = checksum(seed).contentEquals(bytes.copyOfRange(SEED_BYTES, bytes.size))
            return if (isIntact) RecoveryKey(seed) else null
        }

        private fun checksum(seed: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(seed).copyOf(CHECKSUM_BYTES)

        private fun encode(bytes: ByteArray): String {
            val bits = bytes.joinToString("") { (it.toInt() and 0xFF).toString(2).padStart(8, '0') }
            return bits.chunked(BITS_PER_SYMBOL) { ALPHABET[it.toString().toInt(2)] }.joinToString("")
        }

        private fun decode(symbols: String): ByteArray {
            val bits = symbols.map { ALPHABET.indexOf(it).toString(2).padStart(BITS_PER_SYMBOL, '0') }.joinToString("")
            return bits.chunked(8) { it.toString().toInt(2).toByte() }.toByteArray()
        }
    }
}
