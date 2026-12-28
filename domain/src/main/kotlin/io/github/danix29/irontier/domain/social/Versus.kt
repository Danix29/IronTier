package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierRank

enum class Standing {
    AHEAD,
    TIED,

    /** Behind by so little that a few good weeks could turn it around. */
    WITHIN_REACH,
    BEHIND,

    /** Neither has ranked the muscle. */
    UNKNOWN,
}

data class MuscleDuel(val muscle: MuscleGroup, val mine: TierRank, val theirs: TierRank) {
    /** How much the friend leads by; negative when they trail. */
    val gap: Double get() = theirs.score - mine.score

    val standing: Standing = when {
        mine.tier == Tier.UNRANKED && theirs.tier == Tier.UNRANKED -> Standing.UNKNOWN
        mine.tier == Tier.UNRANKED -> Standing.BEHIND
        theirs.tier == Tier.UNRANKED || gap < 0 -> Standing.AHEAD
        gap == 0.0 -> Standing.TIED
        gap <= REACH + ROUNDING -> Standing.WITHIN_REACH
        else -> Standing.BEHIND
    }

    private companion object {
        /** A bit less than one tier. Own design choice. */
        const val REACH = 0.10
        const val ROUNDING = 1e-9
    }
}

/** Muscle by muscle comparison between the user and a friend. */
data class Versus(val duels: Map<MuscleGroup, MuscleDuel>) {
    val wins: Int get() = duels.values.count { it.standing == Standing.AHEAD }
    val losses: Int get() = conquests.size

    /** Muscles where the friend leads, closest first. */
    val conquests: List<MuscleDuel>
        get() = duels.values
            .filter { it.standing == Standing.WITHIN_REACH || it.standing == Standing.BEHIND }
            .sortedBy { it.gap }

    companion object {
        /** Takes scores by muscle. Muscles without one are unranked. */
        fun between(mine: Map<MuscleGroup, Double>, theirs: Map<MuscleGroup, Double>): Versus =
            Versus(MuscleGroup.entries.associateWith { MuscleDuel(it, TierRank.ofScore(mine[it]), TierRank.ofScore(theirs[it])) })
    }
}
