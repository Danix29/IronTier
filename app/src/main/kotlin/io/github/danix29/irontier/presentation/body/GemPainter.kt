package io.github.danix29.irontier.presentation.body

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.motion.drawTriangles
import org.intellij.lang.annotations.Language

/**
 * Draws one muscle as a gem, in figure units. It is meant to be recorded once in a layer: nothing here is cheap
 * enough to run on every frame, and nothing here changes with time.
 */
internal fun DrawScope.drawGem(path: Path, cut: GemCut, material: GemMaterial) =
    drawGem(path, cut, material, Size(BodyFigure.WIDTH, BodyFigure.HEIGHT))

/** @param area of the whole drawing the shape belongs to, which the light crosses from corner to corner. */
internal fun DrawScope.drawGem(path: Path, cut: GemCut, material: GemMaterial, area: Size) {
    drawPath(path, opaque(material.base))
    clipPath(path) {
        drawFacets(cut, material)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) drawSurface(path, cut, material) else drawSheen(cut, material)
    }
    // The bevel: a lit rim that separates the gem from its neighbours on pure black.
    drawPath(
        path,
        Brush.linearGradient(
            listOf(opaque(material.light).copy(alpha = BEVEL_LIGHT), opaque(material.deep).copy(alpha = BEVEL_DARK)),
            start = Offset.Zero,
            end = Offset(area.width, area.height),
        ),
        style = Stroke(width = 0.7f),
    )
}

private fun DrawScope.drawFacets(cut: GemCut, material: GemMaterial) {
    drawTriangles(cut.corners, IntArray(cut.size * 3) { opaque(material.shade(cut, it / 3)).toArgb() })
    if (material.edges > 0) {
        val corners = List(cut.size * 3) { Offset(cut.corners[it * 2], cut.corners[it * 2 + 1]) }
        val lines = List(cut.size) { corners.subList(it * 3, it * 3 + 3) }.flatMap { (a, b, c) -> listOf(a, b, b, c, c, a) }
        drawPoints(lines, PointMode.Lines, Color.White.copy(alpha = material.edges * EDGE_ALPHA), strokeWidth = 0.45f)
    }
}

/** Without shaders: a light from the core and a diagonal sheen. */
private fun DrawScope.drawSheen(cut: GemCut, material: GemMaterial) = cut.stones.forEach { stone ->
    val center = Offset(stone.x, stone.y)
    val radius = stone.radius
    if (material.glow > 0) {
        val core = opaque(material.light).copy(alpha = material.glow * 0.5f)
        drawCircle(Brush.radialGradient(listOf(core, Color.Transparent), center, radius * 0.7f), radius, center)
    }
    if (material.gloss > 0) {
        val shine = Color.White.copy(alpha = material.gloss * 0.22f)
        val sheen = Brush.linearGradient(
            0.30f to Color.Transparent,
            0.42f to shine,
            0.50f to Color.Transparent,
            start = center - Offset(radius, radius),
            end = center + Offset(radius, radius),
        )
        drawCircle(sheen, radius * 1.2f, center)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun DrawScope.drawSurface(path: Path, cut: GemCut, material: GemMaterial) {
    val shader = Surface.shader
    val stones = FloatArray(MAX_STONES * 3)
    cut.stones.take(MAX_STONES).forEachIndexed { index, stone ->
        stones[index * 3] = stone.x
        stones[index * 3 + 1] = stone.y
        stones[index * 3 + 2] = stone.radius
    }
    shader.setFloatUniform("stones", stones)
    shader.setColorUniform("light", (0xFF000000 or material.light.toLong()).toInt())
    shader.setFloatUniform("metal", material.brushed, material.gloss)
    shader.setFloatUniform("crystal", material.glow, material.iridescence, material.sparkle)
    drawPath(path, ShaderBrush(shader))
}

/** Compiled once. Drawing copies its values, so the next gem can change them. Only the main thread draws. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Surface {
    val shader = RuntimeShader(SURFACE)
}

/** Those of the abdomen, the muscle with most pieces, on both sides. */
internal const val MAX_STONES = 10

/**
 * Light on top of the facets, as premultiplied color. Coordinates are figure units.
 * It has no time input on purpose: reflections stay still, so the screen can rest.
 */
@Language("AGSL")
private const val SURFACE = """
uniform float3 stones[$MAX_STONES];
layout(color) uniform half4 light;
uniform float2 metal;
uniform float3 crystal;

float hash(float2 p) {
    return fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
}

// Horizontal streaks of a brushed surface, at two sizes.
float streaks(float2 p) {
    float fine = hash(float2(floor(p.y * 3.2), floor(p.x * 0.06)));
    float wide = hash(float2(floor(p.y * 1.1), 7.0));
    return (fine * 0.65 + wide * 0.35 - 0.5) * 2.0;
}

// Four-pointed stars in some cells of a grid.
float stars(float2 p) {
    float2 cell = floor(p / 13.0);
    float2 center = (cell + 0.25 + 0.5 * float2(hash(cell), hash(cell + 31.0))) * 13.0;
    float2 d = abs(p - center);
    float size = 1.6 + 2.6 * hash(cell + 57.0);
    float cross = max(0.0, 1.0 - (d.x + d.y * 9.0) / size) + max(0.0, 1.0 - (d.y + d.x * 9.0) / size);
    float core = max(0.0, 1.0 - length(d) / (size * 0.4));
    return step(0.62, hash(cell + 11.0)) * min(1.0, cross + core);
}

half4 main(float2 p) {
    // Every piece shines from its own core.
    float core = 0.0;
    for (int i = 0; i < $MAX_STONES; i++) {
        float2 d = (p - stones[i].xy) / max(stones[i].z, 0.001);
        core = max(core, exp(-dot(d, d) * 5.5));
    }

    float streak = metal.x * streaks(p) * 0.20;
    float band = dot(p, float2(0.62, 0.78));
    float sheen = metal.y * 0.20 * pow(0.5 + 0.5 * sin(band * 0.16), 10.0);
    float glow = crystal.x * 0.62 * core;
    float star = crystal.z * stars(p);

    float3 rainbow = 0.5 + 0.5 * cos(6.2832 * (band * 0.018 + float3(0.0, 0.33, 0.67)));
    float irid = crystal.y * (0.35 + 0.25 * sin(band * 0.23));

    float white = clamp(sheen + star, 0.0, 1.0);
    float3 color = light.rgb * (max(streak, 0.0) + glow) + rainbow * irid * 0.6 + float3(white);
    float alpha = clamp(abs(streak) + glow + irid * 0.6 + white, 0.0, 1.0);
    return half4(half3(min(color, float3(alpha))), half(alpha));
}
"""

/** Made once: comparing materials decides whether the gems have to be drawn again. */
internal val Tier.material: GemMaterial get() = tierMaterials.getValue(this)

private val tierMaterials = Tier.entries.associateWith(GemMaterial::of)

/** Sober gem for a data color. */
internal val Color.material: GemMaterial get() = GemMaterial.plain(toArgb() and 0xFFFFFF)

/** Compose color of a 0xRRGGBB value. */
internal fun opaque(rgb: Int) = Color(0xFF000000 or rgb.toLong())

private const val BEVEL_LIGHT = 0.75f
private const val BEVEL_DARK = 0.6f
private const val EDGE_ALPHA = 0.8f
