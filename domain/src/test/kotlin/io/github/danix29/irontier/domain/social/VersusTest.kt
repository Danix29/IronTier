package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.MuscleGroup.BICEPS
import io.github.danix29.irontier.domain.model.MuscleGroup.CHEST
import io.github.danix29.irontier.domain.model.MuscleGroup.LATS
import io.github.danix29.irontier.domain.model.MuscleGroup.QUADS
import io.github.danix29.irontier.domain.tier.Tier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class VersusTest {
    private fun standing(mine: Double?, theirs: Double?): Standing = Versus.between(
        mine = listOfNotNull(mine?.let { CHEST to it }).toMap(),
        theirs = listOfNotNull(theirs?.let { CHEST to it }).toMap(),
    ).duels.getValue(CHEST).standing

    @Test
    fun `the higher score leads`() {
        assertEquals(Standing.AHEAD, standing(mine = 0.7, theirs = 0.6))
        assertEquals(Standing.BEHIND, standing(mine = 0.5, theirs = 0.7))
    }

    @Test
    fun `a small gap is within reach`() {
        assertEquals(Standing.WITHIN_REACH, standing(mine = 0.5, theirs = 0.6))
        assertEquals(Standing.BEHIND, standing(mine = 0.5, theirs = 0.601))
    }

    @Test
    fun `equal scores are a tie`() {
        assertEquals(Standing.TIED, standing(mine = 0.5, theirs = 0.5))
    }

    @Test
    fun `a muscle nobody has ranked is unknown`() {
        assertEquals(Standing.UNKNOWN, standing(mine = null, theirs = null))
    }

    @Test
    fun `a ranked muscle beats an unranked one`() {
        assertEquals(Standing.AHEAD, standing(mine = 0.05, theirs = null))
        // Even a tiny score is not "within reach" of someone who has never trained the muscle.
        assertEquals(Standing.BEHIND, standing(mine = null, theirs = 0.05))
    }

    @Test
    fun `every muscle has a duel with both tiers`() {
        val versus = Versus.between(mapOf(CHEST to 0.76), mapOf(CHEST to 0.40))

        assertEquals(MuscleGroup.entries.toSet(), versus.duels.keys)
        assertEquals(Tier.DIAMOND, versus.duels.getValue(CHEST).mine.tier)
        assertEquals(Tier.SILVER, versus.duels.getValue(CHEST).theirs.tier)
        assertEquals(Tier.UNRANKED, versus.duels.getValue(LATS).mine.tier)
    }

    @Test
    fun `counts wins and losses and lists the closest conquests first`() {
        val versus = Versus.between(
            mine = mapOf(CHEST to 0.8, LATS to 0.5, QUADS to 0.5, BICEPS to 0.5),
            theirs = mapOf(CHEST to 0.7, LATS to 0.58, QUADS to 0.52, BICEPS to 0.9),
        )

        assertEquals(1, versus.wins)
        assertEquals(3, versus.losses)
        assertEquals(listOf(QUADS, LATS, BICEPS), versus.conquests.map { it.muscle })
        assertEquals(0.02, versus.conquests.first().gap, 1e-9)
    }
}
