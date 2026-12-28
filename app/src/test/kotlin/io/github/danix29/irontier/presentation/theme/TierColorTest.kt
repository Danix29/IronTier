package io.github.danix29.irontier.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.danix29.irontier.domain.tier.Tier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TierColorTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `tier names are readable on every background`() {
        (Tier.entries - Tier.UNRANKED).forEach { tier ->
            listOf(IronColors.Black, IronColors.Raised, IronColors.RaisedHigh).forEach { background ->
                assertTrue(contrast(tier.color, background) >= 4.5f, "$tier ${contrast(tier.color, background)}")
            }
        }
    }

    @Test
    fun `text and errors are readable on raised surfaces`() {
        listOf(IronColors.Chalk, IronColors.ChalkMuted, IronColors.Error).forEach {
            assertTrue(contrast(it, IronColors.RaisedHigh) >= 4.5f)
        }
    }

    @Test
    fun `every tier has its own color`() {
        assertEquals(Tier.entries.size, Tier.entries.map { it.color }.toSet().size)
    }

    @Test
    fun `fatigue goes through the whole scale and tolerates values out of range`() {
        assertEquals(IronColors.Recovered, fatigueColor(-1.0))
        assertEquals(IronColors.Recovered, fatigueColor(0.0))
        assertEquals(IronColors.Recovering, fatigueColor(0.5))
        assertEquals(IronColors.Fatigued, fatigueColor(1.0))
        assertEquals(IronColors.Fatigued, fatigueColor(3.0))
    }
}
