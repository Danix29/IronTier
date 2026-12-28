package io.github.danix29.irontier.domain.tier

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TierRankTest {
    @ParameterizedTest
    @CsvSource(
        "0.0, BRONZE", "0.3799, BRONZE",
        "0.38, SILVER", "0.4999, SILVER",
        "0.50, GOLD", "0.6299, GOLD",
        "0.63, PLATINUM", "0.7499, PLATINUM",
        "0.75, DIAMOND", "0.8699, DIAMOND",
        "0.87, RUBY", "0.9999, RUBY",
        "1.0, MASTER", "1.1199, MASTER",
        "1.12, LEGEND", "5.0, LEGEND",
    )
    fun `each tier starts exactly at its threshold`(score: Double, expected: Tier) {
        assertEquals(expected, TierRank.ofScore(score).tier)
    }

    @Test
    fun `no score means unranked`() {
        assertEquals(TierRank.UNRANKED, TierRank.ofScore(null))
    }

    @Test
    fun `floating point noise does not cost a tier`() {
        assertEquals(Tier.MASTER, TierRank.ofScore(0.9999999999).tier)
    }

    @ParameterizedTest
    @CsvSource("0.50, 0.0", "0.565, 0.5", "0.0, 0.0", "0.19, 0.5", "1.12, 1.0", "9.0, 1.0")
    fun `progress is measured within the tier`(score: Double, progress: Double) {
        assertEquals(progress, TierRank.ofScore(score).progressToNext, 0.001)
    }

    @Test
    fun `rejects invalid scores`() {
        assertThrows<IllegalArgumentException> { TierRank.ofScore(-0.1) }
        assertThrows<IllegalArgumentException> { TierRank.ofScore(Double.NaN) }
    }
}
