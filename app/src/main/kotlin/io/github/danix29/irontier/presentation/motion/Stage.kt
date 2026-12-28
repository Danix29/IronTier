package io.github.danix29.irontier.presentation.motion

import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Whether the user has asked the phone to remove animations. Then nothing floats, flies or shakes. */
internal val LocalCalm = staticCompositionLocalOf { false }

/** What is alive around every screen: the rock behind it, lit by a light that follows the hand, and the chalk in front. */
@Composable
internal fun Stage(tint: Color, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var isCalm by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    LifecycleResumeEffect(Unit) {
        isCalm = !ValueAnimator.areAnimatorsEnabled()
        onPauseOrDispose {}
    }
    val light = remember { LightSource() }
    LaunchedEffect(light) { light.shine() }
    CompositionLocalProvider(LocalCalm provides isCalm, LocalLight provides light) {
        ChalkLayer(remember(light, modifier) { with(light) { modifier.followed() } }) {
            Rock(tint, light, Modifier.matchParentSize())
            content()
        }
    }
}

@Composable
private fun Rock(tint: Color, light: LightSource, modifier: Modifier) {
    val color by animateColorAsState(tint, tween(TINT_MILLIS), label = "tint")
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val mesh = RockMesh.of(size.width / density, size.height / density)
            val corners = FloatArray(mesh.corners.size) { mesh.corners[it] * density }
            val colors = IntArray(mesh.size * 3)
            val edges = Path().apply { for (triangle in 0 until mesh.size) addTriangle(corners, triangle) }
            val stroke = Stroke(0.7.dp.toPx())
            onDrawBehind {
                val at = light.position
                mesh.paint(at.x / density, at.y / density, color.toArgb() and 0xFFFFFF, colors)
                drawTriangles(corners, colors)
                val glow = listOf(color.copy(alpha = RockMesh.EDGE_OPACITY), color.copy(alpha = 0f))
                drawPath(edges, Brush.radialGradient(glow, at, mesh.reach * density), style = stroke)
            }
        },
    )
}

/** @param corners six numbers per triangle, and three ARGB [colors]. */
internal fun DrawScope.drawTriangles(corners: FloatArray, colors: IntArray) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        drawIntoCanvas {
            it.nativeCanvas.drawVertices(Canvas.VertexMode.TRIANGLES, corners.size, corners, 0, null, 0, colors, 0, null, 0, 0, white)
        }
        return
    }
    // Older phones cannot draw colored triangles with the GPU.
    for (triangle in 0 until corners.size / 6) {
        val color = Color(colors[triangle * 3])
        if (color.alpha > 0) drawPath(Path().apply { addTriangle(corners, triangle) }, color)
    }
}

private fun Path.addTriangle(corners: FloatArray, triangle: Int) {
    val i = triangle * 6
    moveTo(corners[i], corners[i + 1])
    lineTo(corners[i + 2], corners[i + 3])
    lineTo(corners[i + 4], corners[i + 5])
    close()
}

/** The color of the paint multiplies those of the corners. */
private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
private const val TINT_MILLIS = 900
