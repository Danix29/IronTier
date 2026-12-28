package io.github.danix29.irontier.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance

/** What is pressed sinks and comes back with a little bounce. */
@Composable
internal fun Modifier.sink(source: InteractionSource): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (isPressed) SUNK else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "sink")
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Makes [action] happen again and again, faster and faster, while [source] stays pressed.
 *
 * @return what a tap does: [action], except for the release that ends a long press.
 */
@Composable
internal fun rememberRepeating(source: InteractionSource, action: () -> Unit): () -> Unit {
    val currentAction by rememberUpdatedState(action)
    var hasRepeated by remember { mutableStateOf(false) }
    LaunchedEffect(source) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { press ->
            if (press !is PressInteraction.Press) {
                withFrameNanos {} // The tap that ends a long press comes together with its release.
                hasRepeated = false
                return@collectLatest
            }
            delay(HOLD_MILLIS)
            hasRepeated = true
            var pause = SLOWEST_MILLIS
            while (true) {
                currentAction()
                delay(pause.toLong())
                pause = maxOf(FASTEST_MILLIS, pause * ACCELERATION)
            }
        }
    }
    return { if (!hasRepeated) currentAction() }
}

/** A number whose digits roll up when it grows and down when it shrinks. For everyone else it is one text. */
@Composable
internal fun RollingNumber(value: String, style: TextStyle, modifier: Modifier = Modifier) {
    val shown = remember { arrayOf(value) }
    val grows = remember(value) {
        val before = shown[0].toDecimalOrNull()
        shown[0] = value
        (value.toDecimalOrNull() ?: 0.0) >= (before ?: 0.0)
    }
    Row(modifier.clearAndSetSemantics { text = AnnotatedString(value) }) {
        value.forEachIndexed { index, digit ->
            // Counted from the right, so tens stay tens when the number gets longer.
            key(value.length - index) {
                AnimatedContent(
                    digit,
                    transitionSpec = {
                        val side = if (grows) 1 else -1
                        val enter = slideInVertically(tween(ROLL_MILLIS, easing = EaseOutCubic)) { it * side } + fadeIn(tween(ROLL_MILLIS))
                        enter togetherWith slideOutVertically(tween(ROLL_MILLIS)) { -it * side } + fadeOut(tween(ROLL_MILLIS / 2))
                    },
                    label = "digit",
                ) { Text(it.toString(), style = style, maxLines = 1) }
            }
        }
    }
}

private const val SUNK = 0.955f
private const val HOLD_MILLIS = 400L
private const val SLOWEST_MILLIS = 150f
private const val FASTEST_MILLIS = 45f
private const val ACCELERATION = 0.86f
private const val ROLL_MILLIS = 190
