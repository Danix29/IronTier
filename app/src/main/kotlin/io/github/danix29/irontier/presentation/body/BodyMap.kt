package io.github.danix29.irontier.presentation.body

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy as LayerStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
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
import io.github.danix29.irontier.presentation.motion.LocalLight
import io.github.danix29.irontier.presentation.theme.IronColors

/**
 * One side of the body, with every muscle cut as a gem. Height follows from the width, so both sides fit next to each other.
 *
 * The gems are drawn once into an offscreen layer that only changes with the size or the materials. The chosen muscle is
 * lifted, and the light crosses them, by drawing that layer again: at rest nothing is redrawn.
 */
@Composable
internal fun BodyMap(
    view: BodyView,
    materialOf: (MuscleGroup) -> GemMaterial,
    selected: MuscleGroup?,
    onSelect: (MuscleGroup?) -> Unit,
    modifier: Modifier = Modifier,
    drawGem: DrawScope.(Path, GemCut, GemMaterial) -> Unit = DrawScope::drawGem,
) {
    val muscles = BodyFigure.muscles(view)
    val materials = muscles.keys.associateWith(materialOf)
    val names = muscles.keys.associateWith { stringResource(it.label) }
    val description = stringResource(if (view == BodyView.FRONT) R.string.body_front else R.string.body_back)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val haptics = LocalHapticFeedback.current
    val light = LocalLight.current
    var corner by remember { mutableStateOf(Offset.Zero) }
    // Read through a state, and only to draw: a new map given to the gems would make them all again.
    val lifts by rememberUpdatedState(muscles.keys.associateWith {
        key(it) { animateFloatAsState(if (it == selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "lift") }
    })
    val dim = animateFloatAsState(if (selected == null) 0f else GemLift.DIM, tween(DIM_MILLIS), label = "dim")

    Box(
        modifier
            .aspectRatio(BodyFigure.WIDTH / BodyFigure.HEIGHT)
            .onGloballyPositioned { corner = it.positionInRoot() }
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
                    val muscle = BodyFigure.muscleAt(view, position.x / unit, position.y / unit, tolerance)
                    if (muscle != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    currentOnSelect(muscle)
                }
            },
    ) {
        Spacer(
            Modifier.fillMaxSize().graphicsLayer().drawBehind {
                val unit = size.width / BodyFigure.WIDTH
                scale(unit, unit, pivot = Offset.Zero) { drawPath(BodyFigure.outline, IronColors.Body) }
            },
        )
        Crossfade(materials, animationSpec = tween(FADE_MILLIS), label = "gems") { shown ->
            Gems(view, shown, { lifts }, { dim.value }, { light.position - corner }, drawGem)
        }
    }
}

/** @param lifts how much each muscle is raised, from 0 to 1 with a bounce. Like [dim] and [light], only read to draw. */
@Composable
private fun Gems(
    view: BodyView,
    materials: Map<MuscleGroup, GemMaterial>,
    lifts: () -> Map<MuscleGroup, State<Float>>,
    dim: () -> Float,
    light: () -> Offset,
    drawGem: DrawScope.(Path, GemCut, GemMaterial) -> Unit,
) {
    val muscles = BodyFigure.muscles(view)
    Spacer(
        Modifier.fillMaxSize().graphicsLayer(compositingStrategy = LayerStrategy.Offscreen).drawWithCache {
            val unit = size.width / BodyFigure.WIDTH
            if (unit <= 0f) return@drawWithCache onDrawBehind {}
            val gems = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                record {
                    scale(unit, unit, pivot = Offset.Zero) {
                        muscles.forEach { (muscle, path) ->
                            drawGem(path, BodyFigure.cuts(view).getValue(muscle), materials.getValue(muscle))
                        }
                    }
                }
            }
            val dimmed = obtainGraphicsLayer().apply { record { drawLayer(gems) } }
            onDrawBehind {
                dimmed.alpha = 1 - dim()
                drawLayer(dimmed)
                scale(unit, unit, pivot = Offset.Zero) {
                    lifts().forEach { (muscle, lift) ->
                        if (lift.value > 0f) {
                            drawLifted(muscles.getValue(muscle), BodyFigure.pivots(view).getValue(muscle), lift.value) {
                                scale(1 / unit, 1 / unit, pivot = Offset.Zero) { drawLayer(gems) }
                            }
                        }
                    }
                }
                drawShine(light())
            }
        },
    )
}

/** Each half grows on its own side. */
private fun DrawScope.drawLifted(path: Path, pivot: Offset, lift: Float, drawGems: DrawScope.() -> Unit) {
    val middle = BodyFigure.WIDTH / 2
    val growth = 1 + GemLift.GROWTH * lift
    listOf(0f to pivot, middle to Offset(BodyFigure.WIDTH - pivot.x, pivot.y)).forEach { (left, center) ->
        clipRect(left, 0f, left + middle, BodyFigure.HEIGHT) {
            scale(growth, growth, center) {
                clipPath(path) { drawGems() }
                drawPath(path, IronColors.Chalk.copy(alpha = lift.coerceAtMost(1f)), style = Stroke(width = 1.4f))
            }
        }
    }
}

/** The reflection of the light on whatever gems it passes over. */
private fun DrawScope.drawShine(light: Offset) {
    val reach = Offset(0.8f, 0.6f) * (size.width * SHINE_WIDTH)
    val band = Brush.linearGradient(
        0f to Color.Transparent,
        0.42f to Color.White.copy(alpha = 0.05f),
        0.5f to Color.White.copy(alpha = 0.4f),
        0.58f to Color.White.copy(alpha = 0.05f),
        1f to Color.Transparent,
        start = light - reach,
        end = light + reach,
    )
    drawRect(band, blendMode = BlendMode.SrcAtop)
}

/** A small loose gem, for legends. */
@Composable
internal fun TierGem(tier: Tier, modifier: Modifier = Modifier) {
    Spacer(
        modifier.drawWithCache {
            val unit = size.width / LooseGem.SIZE
            val gem = obtainGraphicsLayer().apply {
                compositingStrategy = CompositingStrategy.Offscreen
                record { scale(unit, unit, pivot = Offset.Zero) { drawGem(LooseGem.path, LooseGem.cut, tier.material, Size(LooseGem.SIZE, LooseGem.SIZE)) } }
            }
            onDrawBehind { drawLayer(gem) }
        },
    )
}

private object LooseGem {
    const val SIZE = 40f
    private const val DATA = "M20,2 L34,9 L38,22 L28,37 L12,37 L2,22 L6,9 Z"
    val path = PathParser().parsePathString(DATA).toPath()
    val cut = GemCut.of(listOf(DATA), mirrorWidth = null)
}

private const val FADE_MILLIS = 350
private const val DIM_MILLIS = 250
private const val SHINE_WIDTH = 0.4f
private val TOUCH_TOLERANCE = 14.dp
