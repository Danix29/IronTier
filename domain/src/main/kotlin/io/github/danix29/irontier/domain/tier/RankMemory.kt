package io.github.danix29.irontier.domain.tier

import io.github.danix29.irontier.domain.model.MuscleGroup
import kotlinx.coroutines.flow.Flow

/** A muscle above every tier it had reached before. */
data class RankUp(val muscle: MuscleGroup, val from: Tier, val to: Tier)

/**
 * @property muscles the highest tier each muscle has reached.
 * @property global the present one, which may also go down.
 */
data class BestRanks(val muscles: Map<MuscleGroup, Tier>, val global: Tier)

interface RankMemory {
    /** Null until something is saved. */
    val ranks: Flow<BestRanks?>

    suspend fun save(ranks: BestRanks)
}
