package io.github.danix29.irontier.presentation.motion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import io.github.danix29.irontier.presentation.theme.IronColors
import kotlinx.coroutines.channels.Channel

/** Chalk over the screen. Frames are only asked for while there is some in the air. */
@Stable
internal class ChalkDust(private val density: Float, private val isStill: Boolean) {
    private val cloud = ChalkCloud()
    private val puffs = Channel<Unit>(Channel.CONFLATED)
    private var frame by mutableIntStateOf(0)

    /** @param at in pixels of the window. */
    fun puff(at: Offset, count: Int, force: Float = 1f, isRing: Boolean = false) {
        if (isStill) return
        cloud.burst(at.x / density, at.y / density, count, force, isRing)
        puffs.trySend(Unit)
    }

    suspend fun float() {
        for (puff in puffs) {
            var last = withFrameNanos { it }
            while (!cloud.isSettled) {
                withFrameNanos { now ->
                    cloud.step((now - last) / 1e9f)
                    last = now
                    frame++
                }
            }
        }
    }

    fun DrawScope.drawGrains() {
        frame // Drawing depends on it, although only the grains are seen.
        cloud.grains.forEach { grain ->
            val center = Offset(grain.x, grain.y) * density
            val radius = grain.radius * density
            val color = IronColors.Chalk.copy(alpha = grain.opacity)
            if (grain.isPuff) {
                drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
            } else {
                drawCircle(color, radius, center)
            }
        }
    }
}

internal val LocalChalk = staticCompositionLocalOf { ChalkDust(density = 1f, isStill = true) }

/** Fills a window: the chalk that anything in [content] raises floats over all of it, and lets touches through. */
@Composable
internal fun ChalkLayer(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current.density
    val isStill = LocalCalm.current
    val dust = remember(density, isStill) { ChalkDust(density, isStill) }
    LaunchedEffect(dust) { dust.float() }
    CompositionLocalProvider(LocalChalk provides dust) {
        Box(modifier) {
            content()
            Spacer(Modifier.matchParentSize().graphicsLayer().drawBehind { with(dust) { drawGrains() } })
        }
    }
}
