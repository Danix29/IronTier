package io.github.danix29.irontier.presentation.body

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.toArgb
import io.github.danix29.irontier.domain.tier.Tier
import org.intellij.lang.annotations.Language

/**
 * Draws one muscle as a gem, in figure units. It is meant to be recorded once in a layer: nothing here is cheap
 * enough to run on every frame, and nothing here changes with time.
 */
internal fun DrawScope.drawGem(path: Path, cut: GemCut, material: GemMaterial) {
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
            end = Offset(BodyFigure.WIDTH, BodyFigure.HEIGHT),
        ),
        style = Stroke(width = 0.7f),
    )
}

private fun DrawScope.drawFacets(cut: GemCut, material: GemMaterial) {
    val colors = List(cut.size) { opaque(material.shade(cut, it)) }
    val corners = List(cut.size * 3) { Offset(cut.corners[it * 2], cut.corners[it * 2 + 1]) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val vertices = Vertices(VertexMode.Triangles, corners, corners, corners.indices.map { colors[it / 3] }, corners.indices.toList())
        drawIntoCanvas { it.drawVertices(vertices, BlendMode.Dst, Paint()) }
    } else {
        // Older phones cannot draw colored triangles with the GPU.
        colors.forEachIndexed { facet, color -> drawPath(trianglePath(corners.subList(facet * 3, facet * 3 + 3)), color) }
    }
    if (material.edges > 0) {
        val lines = List(cut.size) { corners.subList(it * 3, it * 3 + 3) }.flatMap { (a, b, c) -> listOf(a, b, b, c, c, a) }
        drawPoints(lines, PointMode.Lines, Color.White.copy(alpha = material.edges * EDGE_ALPHA), strokeWidth = 0.45f)
    }
}

private fun trianglePath(corners: List<Offset>) = Path().apply {
    moveTo(corners[0].x, corners[0].y)
    lineTo(corners[1].x, corners[1].y)
    lineTo(corners[2].x, corners[2].y)
    close()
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
    val shader = RuntimeShader(SURFACE)
    // One shader serves both halves: it folds the figure at its axis to find the closest stone.
    val stone = cut.stones.first()
    shader.setFloatUniform("stone", stone.x, stone.y, stone.radius)
    shader.setColorUniform("light", (0xFF000000 or material.light.toLong()).toInt())
    shader.setFloatUniform("metal", material.brushed, material.gloss)
    shader.setFloatUniform("crystal", material.glow, material.iridescence, material.sparkle)
    drawPath(path, ShaderBrush(shader))
}

/**
 * Light on top of the facets, as premultiplied color. Coordinates are figure units.
 * It has no time input on purpose: reflections stay still, so the screen can rest.
 */
@Language("AGSL")
private const val SURFACE = """
uniform float3 stone;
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
    float2 fold = float2(100.0 + abs(p.x - 100.0) * sign(stone.x - 100.0), p.y);
    float2 d = (fold - stone.xy) / stone.z;

    float streak = metal.x * streaks(p) * 0.20;
    float band = dot(p, float2(0.62, 0.78));
    float sheen = metal.y * 0.20 * pow(0.5 + 0.5 * sin(band * 0.16), 10.0);
    float glow = crystal.x * 0.62 * exp(-dot(d, d) * 5.5);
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
