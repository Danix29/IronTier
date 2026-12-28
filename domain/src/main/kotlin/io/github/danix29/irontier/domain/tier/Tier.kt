package io.github.danix29.irontier.domain.tier

import kotlin.math.roundToLong

/** @property minScore fraction of the MASTER standard required. BRONZE starts with the first recorded lift. */
enum class Tier(val minScore: Double) {
    UNRANKED(Double.NEGATIVE_INFINITY),
    BRONZE(0.0),
    SILVER(0.38),
    GOLD(0.50),
    PLATINUM(0.63),
    DIAMOND(0.75),
    RUBY(0.87),
    MASTER(1.0),
    LEGEND(1.12),
}

/** @property progressToNext 0..1 within the current tier; always 1 for LEGEND. */
data class TierRank(val tier: Tier, val score: Double, val progressToNext: Double) {
    companion object {
        val UNRANKED = TierRank(Tier.UNRANKED, score = 0.0, progressToNext = 0.0)

        /** @param score null when there is no performance to rank. */
        fun ofScore(score: Double?): TierRank {
            if (score == null) return UNRANKED
            require(score >= 0.0 && score.isFinite()) { "score must be a non-negative number, was $score" }

            // Rounding absorbs floating point noise at the thresholds.
            val rounded = (score * SCORE_PRECISION).roundToLong() / SCORE_PRECISION
            val tier = Tier.entries.last { rounded >= it.minScore }
            val next = Tier.entries.getOrNull(tier.ordinal + 1) ?: return TierRank(tier, rounded, progressToNext = 1.0)
            return TierRank(tier, rounded, (rounded - tier.minScore) / (next.minScore - tier.minScore))
        }

        private const val SCORE_PRECISION = 10_000.0
    }
}
