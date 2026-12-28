package io.github.danix29.irontier.presentation.body

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import kotlinx.coroutines.flow.map

/** One side of the body. Height follows from the width, so both sides fit next to each other. */
@Composable
fun BodyMap(
    view: BodyView,
    colorOf: (MuscleGroup) -> Color,
    selected: MuscleGroup?,
    onSelect: (MuscleGroup?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val muscles = remember(view) { BodyFigure.muscles(view) }
    val colors = muscles.keys.associateWith { muscle ->
        animateColorAsState(colorOf(muscle), tween(COLOR_MILLIS), label = "muscle")
    }
    val names = muscles.keys.associateWith { stringResource(it.label) }
    val description = stringResource(if (view == BodyView.FRONT) R.string.body_front else R.string.body_back)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Canvas(
        modifier
            .aspectRatio(BodyFigure.WIDTH / BodyFigure.HEIGHT)
            .semantics {
                contentDescription = description
                customActions = names.map { (muscle, name) ->
                    CustomAccessibilityAction(name) {
                        currentOnSelect(muscle)
                        true
                    }
                }
            }
            .pointerInput(view) {
                detectTapGestures { position ->
                    val unit = size.width / BodyFigure.WIDTH
                    val tolerance = TOUCH_TOLERANCE.toPx() / unit
                    currentOnSelect(BodyFigure.muscleAt(view, position.x / unit, position.y / unit, tolerance))
                }
            },
    ) {
        val unit = size.width / BodyFigure.WIDTH
        scale(unit, unit, pivot = Offset.Zero) {
            drawPath(BodyFigure.outline, IronColors.Body)
            muscles.forEach { (muscle, path) ->
                val color = colors.getValue(muscle).value
                drawPath(path, if (selected == null || selected == muscle) color else color.copy(alpha = DIMMED))
            }
            selected?.let(muscles::get)?.let { drawPath(it, IronColors.Chalk, style = Stroke(width = 1.6f)) }
        }
    }
}

private const val COLOR_MILLIS = 350
private const val DIMMED = 0.35f
private val TOUCH_TOLERANCE = 14.dp
