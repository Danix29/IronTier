package io.github.danix29.irontier.presentation.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import io.github.danix29.irontier.domain.gym.TimeVerdict
import io.github.danix29.irontier.domain.social.GhostLead
import io.github.danix29.irontier.domain.social.Standing
import io.github.danix29.irontier.domain.tier.Tier

/**
 * The interface is chalk on black. Color is reserved for data, tiers and recovery, so a colored shape always means
 * something and no button can be mistaken for a rank.
 */
object IronColors {
    val Black = Color(0xFF000000)
    val Raised = Color(0xFF0D0D0D)
    val RaisedHigh = Color(0xFF161616)
    val Edge = Color(0xFF2B2A28)
    val Body = Color(0xFF1C1B1A)
    val Untrained = Color(0xFF33312F)

    val Chalk = Color(0xFFF1EDE4)
    val ChalkMuted = Color(0xFFA9A59C)
    val Error = Color(0xFFFF7A6B)

    val Fatigued = Color(0xFFF0563C)
    val Recovering = Color(0xFFE9A93C)
    val Recovered = Color(0xFF3E9C86)
    val Ahead = Color(0xFF55C271)
}

val Tier.color: Color
    get() = when (this) {
        Tier.UNRANKED -> IronColors.Untrained
        Tier.BRONZE -> Color(0xFFC47C48)
        Tier.SILVER -> Color(0xFFB4C0CD)
        Tier.GOLD -> Color(0xFFEDBB3A)
        Tier.PLATINUM -> Color(0xFF45C7B4)
        Tier.DIAMOND -> Color(0xFF5CA8F0)
        Tier.RUBY -> Color(0xFFEA5273)
        Tier.MASTER -> Color(0xFFAC84F0)
        Tier.LEGEND -> Color(0xFFCBF25A)
    }

/** Who wins a muscle. The names of the muscles closest to conquer are also written, for those who cannot tell the colors. */
val Standing.color: Color
    get() = when (this) {
        Standing.AHEAD -> IronColors.Ahead
        Standing.TIED -> IronColors.ChalkMuted
        Standing.WITHIN_REACH -> IronColors.Recovering
        Standing.BEHIND -> IronColors.Fatigued
        Standing.UNKNOWN -> IronColors.Untrained
    }

val GhostLead.color: Color
    get() = when (this) {
        GhostLead.AHEAD -> IronColors.Ahead
        GhostLead.LEVEL -> IronColors.ChalkMuted
        GhostLead.BEHIND -> IronColors.Recovering
    }

val TimeVerdict.color: Color
    get() = when (this) {
        TimeVerdict.OPTIMAL -> IronColors.Recovered
        TimeVerdict.MODERATE -> IronColors.Recovering
        TimeVerdict.SATURATED -> IronColors.Fatigued
    }

/** Continuous heat scale: from recovered through recovering to fatigued. */
fun fatigueColor(fatigue: Double): Color {
    val level = fatigue.coerceIn(0.0, 1.0).toFloat()
    return if (level < 0.5f) {
        lerp(IronColors.Recovered, IronColors.Recovering, level * 2)
    } else {
        lerp(IronColors.Recovering, IronColors.Fatigued, level * 2 - 1)
    }
}
