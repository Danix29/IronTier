package io.github.danix29.irontier.presentation.body

import io.github.danix29.irontier.domain.tier.Tier
import kotlin.math.max
import kotlin.math.pow

/**
 * What a gem is made of. Colors are 0xRRGGBB and the rest goes from 0 to 1 or slightly more.
 * Plain Kotlin, because the web app uses the same materials.
 *
 * @property contrast how much a facet changes with the direction it faces.
 * @property gloss strength of the white reflection.
 * @property fire how much each facet differs from its neighbours, like light bouncing inside a crystal.
 * @property tints other colors some facets take, by [tintStrength].
 * @property edges how visible the lines between facets are.
 * @property brushed metal streaks.
 * @property iridescence color changes along the surface.
 * @property glow light coming from the core.
 * @property sparkle small stars.
 */
internal data class GemMaterial(
    val deep: Int,
    val base: Int,
    val light: Int,
    val contrast: Float,
    val gloss: Float = 0f,
    val fire: Float = 0f,
    val tints: List<Int> = emptyList(),
    val tintStrength: Float = 0f,
    val edges: Float = 0f,
    val brushed: Float = 0f,
    val iridescence: Float = 0f,
    val glow: Float = 0f,
    val sparkle: Float = 0f,
) {
    /** Color of a facet, lit from the upper left. */
    fun shade(cut: GemCut, facet: Int): Int {
        val x = cut.normals[facet * 3]
        val y = cut.normals[facet * 3 + 1]
        val z = cut.normals[facet * 3 + 2]
        val lit = x * LIGHT_X + y * LIGHT_Y + z * LIGHT_Z
        val level = 0.5f + (lit - NEUTRAL) * contrast + (noise(facet, 1) - 0.5f) * fire
        val reflection = max(0f, x * HALF_X + y * HALF_Y + z * HALF_Z).pow(SHININESS) * gloss
        val tint = tints.getOrNull((noise(facet, 2) * tints.size).toInt())
        val body = if (tint == null) base else mix(base, tint, tintStrength * (0.4f + 0.6f * noise(facet, 3)))
        val ramp = if (level < 0.5f) mix(deep, body, level * 2) else mix(body, light, level * 2 - 1)
        return mix(ramp, WHITE, reflection)
    }

    companion object {
        private const val WHITE = 0xFFFFFF
        private const val LIGHT_X = -0.42f
        private const val LIGHT_Y = -0.66f
        private const val LIGHT_Z = 0.62f
        private const val HALF_X = -0.24f
        private const val HALF_Y = -0.38f
        private const val HALF_Z = 0.89f
        private const val SHININESS = 14

        /** How lit the average facet is: it shows the base color. */
        private const val NEUTRAL = 0.5f

        fun of(tier: Tier): GemMaterial = when (tier) {
            Tier.UNRANKED -> GemMaterial(0x121111, 0x2B2927, 0x55514C, contrast = 0.55f, gloss = 0.05f, fire = 0.12f, edges = 0.06f)
            Tier.BRONZE -> GemMaterial(
                0x4A1E08, 0xBC6A33, 0xFFC08A, contrast = 1.05f, gloss = 0.45f, fire = 0.1f, brushed = 0.4f,
            )
            Tier.SILVER -> GemMaterial(
                0x47525F, 0xAEBBC9, 0xF2F8FF, contrast = 0.9f, gloss = 0.5f, fire = 0.1f, brushed = 0.3f, sparkle = 0.7f,
            )
            Tier.GOLD -> GemMaterial(
                0x7A4503, 0xEDB52E, 0xFFF1A6, contrast = 1.15f, gloss = 0.6f, fire = 0.22f, edges = 0.12f, sparkle = 0.3f,
            )
            Tier.PLATINUM -> GemMaterial(
                0x0D5553, 0x45C7B4, 0xDFFFF9, contrast = 0.95f, gloss = 0.65f, fire = 0.12f, iridescence = 0.35f,
            )
            Tier.DIAMOND -> GemMaterial(
                0x143F8C, 0x5CA8F0, 0xF4FBFF, contrast = 1.2f, gloss = 0.8f, fire = 0.6f, edges = 0.28f, sparkle = 0.9f,
            )
            Tier.RUBY -> GemMaterial(
                0x36000E, 0xB80D36, 0xFF4A68, contrast = 1.1f, gloss = 0.4f, fire = 0.4f, edges = 0.1f, glow = 0.42f,
            )
            Tier.MASTER -> GemMaterial(
                0x21065A, 0x8347E6, 0xDDC4FF, contrast = 1.1f, gloss = 0.6f, fire = 0.42f,
                tints = listOf(0x8347E6, 0x8347E6, 0x23C48F), tintStrength = 0.7f, edges = 0.14f, glow = 0.35f,
            )
            Tier.LEGEND -> GemMaterial(
                0x2E6B14, 0xBFEB45, 0xF6FFC4, contrast = 1.05f, gloss = 0.5f, fire = 0.5f,
                tints = listOf(0xCBF25A, 0x5CF0C8, 0x62B4FF, 0xCBF25A, 0xD58BFF, 0xFF8FC0, 0xFFD75A), tintStrength = 0.85f,
                edges = 0.55f, iridescence = 0.3f, sparkle = 1f,
            )
        }

        /** Sober version for data that is not a rank, where the color has to be read exactly. */
        fun plain(color: Int) = GemMaterial(
            deep = mix(0, color, 0.5f), base = color, light = mix(color, WHITE, 0.4f), contrast = 0.6f, gloss = 0.12f, fire = 0.08f,
        )
    }
}

/** Between two 0xRRGGBB colors. */
internal fun mix(from: Int, to: Int, part: Float): Int {
    val t = part.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return (a + (b - a) * t + 0.5f).toInt() shl shift
    }
    return channel(16) or channel(8) or channel(0)
}
