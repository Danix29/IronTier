package io.github.danix29.irontier.presentation.body

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.motion.ChalkLayer
import io.github.danix29.irontier.presentation.motion.LocalCalm
import io.github.danix29.irontier.presentation.motion.LocalChalk
import io.github.danix29.irontier.presentation.motion.RankUpScene
import io.github.danix29.irontier.presentation.motion.drawTriangles
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The old gem breaks and the new one is carved, over the whole screen. The first touch jumps to the end and the next one
 * closes it. Without animations it is a still picture.
 *
 * @param rises the highest tier first, which is the one shown; the rest are listed.
 */
@Composable
internal fun RankUpMoment(rises: List<RankUp>, onDone: () -> Unit) {
    Dialog(onDone, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        ChalkLayer(Modifier.fillMaxSize().background(IronColors.Black)) { Movie(rises, onDone) }
    }
}

@Composable
private fun Movie(rises: List<RankUp>, onDone: () -> Unit) {
    val rise = rises.first()
    val scene = remember(rise) { RankUpScene.of(rise.muscle, rise.from, rise.to) }
    val isCalm = LocalCalm.current
    val time = remember { Animatable(if (isCalm) RankUpScene.END else 0f) }
    val scope = rememberCoroutineScope()
    val chalk = LocalChalk.current
    val haptics = LocalHapticFeedback.current
    val size = remember { arrayOf(IntSize.Zero) }
    LaunchedEffect(Unit) { time.animateTo(RankUpScene.END, tween((RankUpScene.END * 1000).toInt(), easing = LinearEasing)) }
    LaunchedEffect(chalk) {
        snapshotFlow { time.value >= RankUpScene.BREAK }.first { it }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        chalk.puff(Offset(size[0].width / 2f, size[0].height * CENTER), CHALK, force = 1.7f, isRing = true)
    }

    Box(
        Modifier.fillMaxSize().onSizeChanged { size[0] = it }.clickable(
            interactionSource = null,
            indication = null,
            onClickLabel = stringResource(R.string.rank_up_close),
        ) {
            if (time.value < RankUpScene.END) scope.launch { time.snapTo(RankUpScene.END) } else onDone()
        },
    ) {
        Gem(rise, scene) { time.value }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = ScreenPadding)) {
            Spacer(Modifier.weight(0.6f))
            Column(
                Modifier.weight(0.4f).fillMaxWidth().graphicsLayer {
                    val shown = ((time.value - TEXT_START) / TEXT_SECONDS).coerceIn(0f, 1f)
                    alpha = min(1f, shown * 3)
                    val scale = 1 + 0.7f * (1 - EaseOutBack.transform(shown))
                    scaleX = scale
                    scaleY = scale
                },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Texts(rises) }
        }
    }
}

@Composable
private fun Texts(rises: List<RankUp>) {
    val rise = rises.first()
    Text(
        stringResource(rise.to.label),
        color = rise.to.color,
        style = MaterialTheme.typography.displayLarge,
        autoSize = TextAutoSize.StepBased(minFontSize = 40.sp, maxFontSize = 88.sp),
        maxLines = 1,
    )
    val muscle = stringResource(rise.muscle.label)
    val tier = stringResource(rise.to.label)
    Text(
        if (rise.from == Tier.UNRANKED) {
            stringResource(R.string.rank_up_first, muscle, tier)
        } else {
            stringResource(R.string.rank_up, muscle, stringResource(rise.from.label), tier)
        },
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
    )
    val others = rises.drop(1).map { stringResource(R.string.rank_up_other, stringResource(it.muscle.label), stringResource(it.to.label)) }
    if (others.isNotEmpty()) Hint(others.joinToString(), textAlign = TextAlign.Center)
}

@Composable
private fun Gem(rise: RankUp, scene: RankUpScene, time: () -> Float) {
    val path = BodyFigure.muscles(if (scene.isFront) BodyView.FRONT else BodyView.BACK).getValue(rise.muscle)
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val unit = minOf(
                size.width * 0.8f / (scene.right - scene.left),
                size.height * 0.4f / (scene.bottom - scene.top),
                LARGEST_UNIT.toPx(),
            )
            val inPlace: DrawScope.(DrawScope.() -> Unit) -> Unit = { draw ->
                withTransform({
                    translate(size.width / 2 - BodyFigure.WIDTH / 2 * unit, size.height * CENTER - (scene.top + scene.bottom) / 2 * unit)
                    scale(unit, unit, pivot = Offset.Zero)
                }) { draw() }
            }
            val (old, new) = listOf(scene.old, scene.new).map { material ->
                obtainGraphicsLayer().apply {
                    compositingStrategy = CompositingStrategy.Offscreen
                    record { inPlace { drawGem(path, scene.cut, material) } }
                }
            }
            val corners = FloatArray(scene.cut.size * 6)
            val colors = IntArray(scene.cut.size * 3)
            onDrawBehind {
                val now = time()
                if (now >= RankUpScene.BREAK) drawHalo(rise.to.color, RankUpScene.halo(now))
                val shake = RankUpScene.shake(now).dp.toPx()
                translate(sin(now * 95) * shake, cos(now * 83) * shake) {
                    if (now < RankUpScene.BREAK) {
                        old.alpha = min(1f, now / APPEARING)
                        drawLayer(old)
                        inPlace { clipPath(path) { drawCracks(scene, now) } }
                        return@translate
                    }
                    if (now < RankUpScene.CARVED) {
                        scene.shards(now, corners, colors)
                        inPlace { drawTriangles(corners, colors) }
                    }
                    val finish = ((now - RankUpScene.CARVED) / APPEARING).coerceIn(0f, 1f)
                    if (finish < 1f) {
                        scene.facets(now, corners, colors)
                        inPlace { clipPath(path) { drawTriangles(corners, colors) } }
                    }
                    if (finish > 0f) {
                        new.alpha = finish
                        drawLayer(new)
                    }
                    val sweep = RankUpScene.sweep(now)
                    if (sweep > 0f && sweep < 1f) inPlace { clipPath(path) { drawSweep(scene, sweep) } }
                }
            }
        },
    )
}

private fun DrawScope.drawHalo(color: Color, spread: Float) {
    val center = Offset(size.width / 2, size.height * CENTER)
    val radius = size.width * (0.3f + 0.75f * EaseOutCubic.transform(spread))
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.42f * (1 - spread * 0.55f)), Color.Transparent), center, radius), radius, center)
}

private fun DrawScope.drawCracks(scene: RankUpScene, time: Float) {
    val cracks = scene.cracks(time)
    val c = scene.cut.corners
    val lines = (0 until scene.cut.size).filter { scene.isCracked(it, time) }
        .flatMap { listOf(Offset(c[it * 6], c[it * 6 + 1]), Offset(c[it * 6 + 4], c[it * 6 + 5])) }
    drawPoints(lines, PointMode.Lines, Color.White.copy(alpha = 0.9f * cracks), strokeWidth = 0.35f + 0.9f * cracks)
}

private fun DrawScope.drawSweep(scene: RankUpScene, progress: Float) {
    val x = scene.left - 30 + (scene.right - scene.left + 60) * progress
    val band = Brush.linearGradient(
        listOf(Color.Transparent, Color.White.copy(alpha = 0.8f), Color.Transparent),
        start = Offset(x - 14, scene.top),
        end = Offset(x + 14, scene.top + 12),
    )
    drawRect(band, Offset(scene.left, scene.top), Size(scene.right - scene.left, scene.bottom - scene.top))
}

/** Height of the gem on the screen. */
private const val CENTER = 0.34f
private const val CHALK = 70
private const val APPEARING = 0.3f
private const val TEXT_START = RankUpScene.BREAK + 0.42f
private const val TEXT_SECONDS = 0.38f
private val LARGEST_UNIT = 7.dp
