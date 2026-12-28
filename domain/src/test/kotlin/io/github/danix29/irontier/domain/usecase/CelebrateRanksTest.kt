package io.github.danix29.irontier.domain.usecase

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.BestRanks
import io.github.danix29.irontier.domain.tier.MuscleTier
import io.github.danix29.irontier.domain.tier.RankMemory
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierRank
import io.github.danix29.irontier.domain.tier.TierReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CelebrateRanksTest {
    private val memory = object : RankMemory {
        val saved = MutableStateFlow<BestRanks?>(null)
        var writes = 0
        override val ranks: Flow<BestRanks?> = saved

        override suspend fun save(ranks: BestRanks) {
            saved.value = ranks
            writes++
        }
    }
    private val celebrate = CelebrateRanks(memory)

    private fun report(vararg tiers: Pair<MuscleGroup, Tier>, global: Tier = Tier.BRONZE): TierReport {
        fun rank(tier: Tier) = if (tier == Tier.UNRANKED) TierRank.UNRANKED else TierRank.ofScore(tier.minScore)
        val given = tiers.toMap()
        return TierReport(rank(global), MuscleGroup.entries.associateWith { MuscleTier(rank(given[it] ?: Tier.UNRANKED), null, 0.0, 0.0) })
    }

    @Test
    fun `the first time nothing is celebrated, only remembered`() = runTest {
        assertEquals(emptyList<RankUp>(), celebrate(report(MuscleGroup.CHEST to Tier.GOLD, global = Tier.SILVER)))

        assertEquals(Tier.GOLD, memory.saved.value?.muscles?.get(MuscleGroup.CHEST))
        assertEquals(Tier.SILVER, memory.saved.value?.global)
    }

    @Test
    fun `a rise is celebrated once`() = runTest {
        celebrate(report(MuscleGroup.CHEST to Tier.GOLD))

        val risen = report(MuscleGroup.CHEST to Tier.PLATINUM)
        assertEquals(listOf(RankUp(MuscleGroup.CHEST, Tier.GOLD, Tier.PLATINUM)), celebrate(risen))
        assertEquals(emptyList<RankUp>(), celebrate(risen))
    }

    @Test
    fun `recovering a tier already reached is not a rise`() = runTest {
        celebrate(report(MuscleGroup.CHEST to Tier.PLATINUM))
        celebrate(report(MuscleGroup.CHEST to Tier.GOLD))

        assertEquals(emptyList<RankUp>(), celebrate(report(MuscleGroup.CHEST to Tier.PLATINUM)))
    }

    @Test
    fun `a rise waits for the end of the session`() = runTest {
        celebrate(report(MuscleGroup.CHEST to Tier.GOLD))
        val risen = report(MuscleGroup.CHEST to Tier.PLATINUM)

        assertEquals(emptyList<RankUp>(), celebrate(risen, isTraining = true))
        assertEquals(1, celebrate(risen).size)
    }

    @Test
    fun `the highest tier comes first`() = runTest {
        celebrate(report())

        val rises = celebrate(report(MuscleGroup.CHEST to Tier.BRONZE, MuscleGroup.QUADS to Tier.RUBY, MuscleGroup.BICEPS to Tier.SILVER))

        assertEquals(listOf(MuscleGroup.QUADS, MuscleGroup.BICEPS, MuscleGroup.CHEST), rises.map { it.muscle })
    }

    @Test
    fun `the global tier follows the present, up and down, and nothing is written in vain`() = runTest {
        celebrate(report(global = Tier.GOLD))
        celebrate(report(global = Tier.SILVER))
        assertEquals(Tier.SILVER, memory.saved.value?.global)

        celebrate(report(global = Tier.SILVER))
        assertEquals(2, memory.writes)
    }
}
