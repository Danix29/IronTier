package io.github.danix29.irontier.presentation.session

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.motion.LocalCalm
import io.github.danix29.irontier.presentation.motion.LocalChalk
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The record falls on the screen like a stamp, and leaves by itself. Touches go through it: the next set never waits.
 *
 * @param shake moved by the blow, in density-independent pixels, for whatever is under the stamp.
 */
@Composable
internal fun RecordStamp(set: PerformedSet, shake: Animatable<Float, AnimationVector1D>, onEnd: () -> Unit, modifier: Modifier = Modifier) {
    val isCalm = LocalCalm.current
    val chalk = LocalChalk.current
    val haptics = LocalHapticFeedback.current
    val currentOnEnd by rememberUpdatedState(onEnd)
    val time = remember(set) { Animatable(if (isCalm) SETTLED else 0f) }
    val target = remember { arrayOf(Offset.Zero) }
    LaunchedEffect(set) {
        if (isCalm) {
            delay((LEAVES * 1000).toLong())
            return@LaunchedEffect currentOnEnd()
        }
        launch {
            snapshotFlow { time.value >= BLOW }.first { it }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            chalk.puff(target[0], RECORD_CHALK, force = 2f, isRing = true)
            shake.animateTo(0f, keyframes {
                durationMillis = 300
                -9f at 60
                7f at 120
                -5f at 180
                3f at 240
            })
        }
        time.animateTo(END, tween((END * 1000).toInt(), easing = LinearEasing))
        currentOnEnd()
    }
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = ((END - time.value) / (END - LEAVES)).coerceIn(0f, 1f) }
            // Darkness behind the letters, so they are read over anything.
            .drawBehind {
                val radius = size.width * 0.6f
                scale(1f, 0.6f) { drawCircle(Brush.radialGradient(*SHADE, center = center, radius = radius), radius) }
            }
            .padding(horizontal = ScreenPadding, vertical = 40.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            setText(set),
            Modifier.onGloballyPositioned { target[0] = it.boundsInRoot().center }.graphicsLayer {
                val scale = if (time.value < BLOW) {
                    lerp(3.2f, 0.94f, FALL.transform(time.value / BLOW))
                } else {
                    lerp(0.94f, 1f, ((time.value - BLOW) / 0.08f).coerceAtMost(1f))
                }
                scaleX = scale
                scaleY = scale
                alpha = (time.value / BLOW * 2).coerceAtMost(1f)
            },
            autoSize = TextAutoSize.StepBased(minFontSize = 32.sp, maxFontSize = 72.sp),
            style = MaterialTheme.typography.displayMedium,
            maxLines = 1,
        )
        Text(
            stringResource(R.string.record),
            Modifier.graphicsLayer {
                val shown = EaseOutCubic.transform(((time.value - 0.32f) / 0.26f).coerceIn(0f, 1f))
                alpha = shown
                translationY = 14.dp.toPx() * (1 - shown)
            },
            style = MaterialTheme.typography.headlineLarge,
            color = Tier.GOLD.color,
        )
    }
}

/** Time left inside a ring that empties once per second, and beats with the last ones. */
@Composable
internal fun RestRing(remaining: Duration, total: Duration, modifier: Modifier = Modifier) {
    val fraction = animateFloatAsState(
        remaining.toMillis().toFloat() / total.toMillis().coerceAtLeast(1),
        tween(RING_MILLIS, easing = EaseOutCubic),
        label = "rest",
    )
    val beat = remember { Animatable(1f) }
    val isCalm = LocalCalm.current
    val haptics = LocalHapticFeedback.current
    val seconds = (remaining.toMillis() + 999) / 1000
    LaunchedEffect(seconds) {
        if (isCalm || seconds !in 1..BEATS) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        beat.animateTo(1f, keyframes {
            durationMillis = 420
            1.13f at 125
        })
    }
    Box(
        modifier
            .size(112.dp)
            .graphicsLayer {
                scaleX = beat.value
                scaleY = beat.value
            }
            .drawBehind {
                val width = 7.dp.toPx()
                val inset = Offset(width / 2, width / 2)
                val oval = Size(size.width - width, size.height - width)
                drawArc(IronColors.Edge, 0f, 360f, useCenter = false, inset, oval, style = Stroke(width))
                val sweep = 360 * fraction.value.coerceIn(0f, 1f)
                drawArc(IronColors.Chalk, -90f, sweep, useCenter = false, inset, oval, style = Stroke(width, cap = StrokeCap.Round))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            formatCountdown(remaining),
            Modifier.padding(horizontal = 14.dp),
            autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 38.sp),
            style = MaterialTheme.typography.headlineLarge,
            maxLines = 1,
        )
    }
}

/** Knows which sets have just been logged, so only those come flying from the button. */
internal class Arrivals(private var known: Int) {
    fun isNew(index: Int): Boolean = (index >= known).also { if (it) known = index + 1 }

    /** After undoing a set, the next one is new again. */
    fun limit(count: Int) {
        known = minOf(known, count)
    }
}

@Composable
internal fun Modifier.arriving(arrivals: Arrivals, index: Int): Modifier {
    val isCalm = LocalCalm.current
    val flight = remember { Animatable(if (arrivals.isNew(index) && !isCalm) 0f else 1f) }
    LaunchedEffect(Unit) { flight.animateTo(1f, tween(FLIGHT_MILLIS, easing = LANDING)) }
    return graphicsLayer {
        translationY = 160.dp.toPx() * (1 - flight.value)
        alpha = 0.2f + 0.8f * (flight.value * 2).coerceAtMost(1f)
        scaleX = 0.94f + 0.06f * flight.value
        scaleY = scaleX
    }
}

private const val BLOW = 0.225f
private const val SETTLED = 0.8f
private const val LEAVES = 1.5f
private const val END = 1.75f
private const val RECORD_CHALK = 110
private const val RING_MILLIS = 450
private const val BEATS = 3
private const val FLIGHT_MILLIS = 430
private val FALL = CubicBezierEasing(0.6f, 0f, 0.9f, 0.6f)
private val LANDING = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)
private val SHADE = arrayOf(
    0f to IronColors.Black.copy(alpha = 0.96f),
    0.65f to IronColors.Black.copy(alpha = 0.9f),
    1f to IronColors.Black.copy(alpha = 0f),
)
