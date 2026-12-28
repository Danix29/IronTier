package io.github.danix29.irontier.presentation.body

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors

/**
 * One side of the body, with every muscle cut as a gem. Height follows from the width, so both sides fit next to each other.
 *
 * The gems are drawn once into an offscreen layer that only changes with the size or the materials. Selecting a muscle
 * reuses that layer, and the single flash of light that answers a touch ends by itself: at rest nothing is redrawn.
 */
@Composable
internal fun BodyMap(
    view: BodyView,
    materialOf: (MuscleGroup) -> GemMaterial,
    selected: MuscleGroup?,
    onSelect: (MuscleGroup?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val muscles = BodyFigure.muscles(view)
    val materials = muscles.keys.associateWith(materialOf)
    val names = muscles.keys.associateWith { stringResource(it.label) }
    val description = stringResource(if (view == BodyView.FRONT) R.string.body_front else R.string.body_back)
    val currentOnSelect by rememberUpdatedState(onSelect)

    Box(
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
        Crossfade(materials, animationSpec = tween(FADE_MILLIS), label = "gems") { Gems(view, it, selected) }
    }
}

@Composable
private fun Gems(view: BodyView, materials: Map<MuscleGroup, GemMaterial>, selected: MuscleGroup?) {
    val glint = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected == null) return@LaunchedEffect
        glint.snapTo(0f)
        glint.animateTo(1f, tween(GLINT_MILLIS))
    }
    val muscles = BodyFigure.muscles(view)

    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val unit = size.width / BodyFigure.WIDTH
            val gems = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                record {
                    scale(unit, unit, pivot = Offset.Zero) {
                        drawPath(BodyFigure.outline, IronColors.Body)
                        muscles.forEach { (muscle, path) ->
                            drawGem(path, BodyFigure.cuts(view).getValue(muscle), materials.getValue(muscle))
                        }
                    }
                }
            }
            val dimmed = obtainGraphicsLayer().apply {
                alpha = DIMMED
                record { drawLayer(gems) }
            }
            onDrawBehind { drawSelection(gems, dimmed, selected?.let(muscles::get), unit) { glint.value } }
        },
    )
}

/** A small loose gem, for legends. */
@Composable
internal fun TierGem(tier: Tier, modifier: Modifier = Modifier) {
    Spacer(
        modifier.drawWithCache {
            val unit = size.width / LooseGem.SIZE
            val gem = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                record { scale(unit, unit, pivot = Offset.Zero) { drawGem(LooseGem.path, LooseGem.cut, tier.material) } }
            }
            onDrawBehind { drawLayer(gem) }
        },
    )
}

private object LooseGem {
    const val SIZE = 40f
    private const val DATA = "M20,2 L34,9 L38,22 L28,37 L12,37 L2,22 L6,9 Z"
    val path = PathParser().parsePathString(DATA).toPath()
    val cut = GemCut.of(listOf(DATA), SIZE)
}

/** @param glint read only when a muscle is selected, so the animation cannot wake up a map without selection. */
private fun DrawScope.drawSelection(gems: GraphicsLayer, dimmed: GraphicsLayer, path: Path?, unit: Float, glint: () -> Float) {
    if (path == null) return drawLayer(gems)
    drawLayer(dimmed)
    scale(unit, unit, pivot = Offset.Zero) {
        clipPath(path) {
            scale(1 / unit, 1 / unit, pivot = Offset.Zero) { drawLayer(gems) }
            val progress = glint()
            if (progress < 1f) drawGlint(path, progress)
        }
        drawPath(path, IronColors.Chalk, style = Stroke(width = 1.6f))
    }
}

/** A band of light that crosses the muscle once. */
private fun DrawScope.drawGlint(path: Path, progress: Float) {
    val bounds = path.getBounds()
    val travel = bounds.width + bounds.height
    val position = bounds.topLeft + Offset(1f, 1f) * (travel * (progress * 1.2f - 0.1f) / 2)
    val band = Offset(1f, 1f) * GLINT_WIDTH
    val light = Color.White.copy(alpha = 0.75f * (1 - progress))
    drawRect(
        Brush.linearGradient(listOf(Color.Transparent, light, Color.Transparent), position - band, position + band),
        topLeft = bounds.topLeft,
        size = bounds.size,
        blendMode = BlendMode.Plus,
    )
}

private const val FADE_MILLIS = 350
private const val GLINT_MILLIS = 550
private const val GLINT_WIDTH = 14f
private const val DIMMED = 0.35f
private val TOUCH_TOLERANCE = 14.dp
