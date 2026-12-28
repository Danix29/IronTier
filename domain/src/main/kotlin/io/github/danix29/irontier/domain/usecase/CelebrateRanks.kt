package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.RankMemory
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierReport
import kotlinx.coroutines.flow.first

/**
 * What has risen since the last time, highest tier first. Each tier of a muscle is celebrated once: going down and up
 * around a threshold is not a new achievement. The first time there is nothing to compare with, so nothing is. During a
 * session it waits for the end, because a set may still be undone.
 */
class CelebrateRanks(private val memory: RankMemory) {
    suspend operator fun invoke(tiers: TierReport, isTraining: Boolean = false): List<RankUp> {
        val known = memory.ranks.first()
        if (known != null && isTraining) return emptyList()
        val present = tiers.muscles.mapValues { it.value.rank.tier }
        val best = present.mapValues { (muscle, tier) -> maxOf(tier, known?.muscles?.get(muscle) ?: tier) }
        val ranks = BestRanks(best, tiers.global.tier)
        if (ranks != known) memory.save(ranks)
        if (known == null) return emptyList()
        return best.mapNotNull { (muscle, tier) ->
            val before = known.muscles[muscle] ?: Tier.UNRANKED
            if (tier > before) RankUp(muscle, before, tier) else null
        }.sortedByDescending { it.to }
    }
}
