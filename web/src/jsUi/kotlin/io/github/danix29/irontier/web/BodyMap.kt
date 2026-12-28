package io.github.danix29.irontier.web

import androidx.compose.ui.graphics.Color
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.body.BodyPaths
import io.github.danix29.irontier.presentation.body.GemCut
import io.github.danix29.irontier.presentation.body.GemMaterial
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.round
import kotlin.math.sin
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element

internal external class Path2D(data: String = definedExternally) {
    fun addPath(path: Path2D, transform: dynamic = definedExternally)
}

internal enum class BodyView { FRONT, BACK }

/** Geometry of the figure, parsed once, in the same units as in the app. */
private object BodyFigure {
    const val WIDTH = 200.0
    const val HEIGHT = 460.0

    class Muscle(val path: Path2D, val cut: GemCut)

    val outline = symmetric(listOf(BodyPaths.OUTLINE))
    val muscles: Map<BodyView, Map<MuscleGroup, Muscle>> = BodyView.entries.associateWith { view ->
        (if (view == BodyView.FRONT) BodyPaths.front else BodyPaths.back)
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, paths) -> Muscle(symmetric(paths), GemCut.of(paths, WIDTH.toFloat())) }
    }

    private fun symmetric(paths: List<String>) = Path2D().also { whole ->
        val mirror = js("({ a: -1, b: 0, c: 0, d: 1, e: 200, f: 0 })")
        paths.map(::Path2D).forEach {
            whole.addPath(it)
            whole.addPath(it, mirror)
        }
    }

    /** The muscle under a point or, if there is none, the closest within [tolerance]: fingers are wider than a triceps. */
    fun muscleAt(context: dynamic, view: BodyView, x: Double, y: Double, tolerance: Double): MuscleGroup? {
        fun at(x: Double, y: Double) =
            muscles.getValue(view).entries.firstOrNull { (_, muscle) -> context.isPointInPath(muscle.path, x, y) as Boolean }?.key
        context.setTransform(1, 0, 0, 1, 0, 0)
        at(x, y)?.let { return it }
        for (ring in 1..RINGS) {
            for (step in 0 until DIRECTIONS) {
                val angle = 2 * PI * step / DIRECTIONS
                at(x + tolerance * ring / RINGS * cos(angle), y + tolerance * ring / RINGS * sin(angle))?.let { return it }
            }
        }
        return null
    }

    private const val RINGS = 4
    private const val DIRECTIONS = 12
}

/** Comparing materials decides whether the gems have to be drawn again, so each one is made once. */
internal val tierMaterials: Map<Tier, GemMaterial> = Tier.entries.associateWith(GemMaterial::of)

internal fun Color.material(): GemMaterial = GemMaterial.plain(rgb)

private fun css(rgb: Int, alpha: Double = 1.0) = "rgba(${(rgb shr 16) and 0xFF},${(rgb shr 8) and 0xFF},${rgb and 0xFF},$alpha)"

/** The gem of GemPainter.kt, as phones without shaders see it: facets, the light of the core, a sheen and the bevel. */
private fun drawGem(context: dynamic, path: Path2D, cut: GemCut, material: GemMaterial, width: Double, height: Double) {
    context.save()
    context.clip(path)
    context.fillStyle = css(material.base)
    context.fillRect(0, 0, width, height)
    context.lineJoin = "round"
    for (facet in 0 until cut.size) {
        val c = cut.corners
        val i = facet * 6
        context.beginPath()
        context.moveTo(c[i], c[i + 1])
        context.lineTo(c[i + 2], c[i + 3])
        context.lineTo(c[i + 4], c[i + 5])
        context.closePath()
        val color = css(material.shade(cut, facet))
        context.fillStyle = color
        context.fill()
        // Covers the seam that smoothing leaves between two triangles.
        context.strokeStyle = color
        context.lineWidth = 0.35
        context.stroke()
        if (material.edges > 0) {
            context.strokeStyle = css(0xFFFFFF, material.edges * 0.8)
            context.stroke()
        }
    }
    cut.stones.forEach { stone -> drawLights(context, material, stone.x.toDouble(), stone.y.toDouble(), stone.radius.toDouble()) }
    context.restore()
    val bevel = context.createLinearGradient(0, 0, width, height)
    bevel.addColorStop(0, css(material.light, 0.75))
    bevel.addColorStop(1, css(material.deep, 0.6))
    context.strokeStyle = bevel
    context.lineWidth = 0.7
    context.stroke(path)
}

private fun drawLights(context: dynamic, material: GemMaterial, x: Double, y: Double, radius: Double) {
    if (material.glow > 0) {
        val core = context.createRadialGradient(x, y, 0, x, y, radius * 0.7)
        core.addColorStop(0, css(material.light, material.glow * 0.5))
        core.addColorStop(1, css(material.light, 0.0))
        context.fillStyle = core
        context.fillRect(x - radius, y - radius, radius * 2, radius * 2)
    }
    if (material.gloss > 0) {
        val sheen = context.createLinearGradient(x - radius, y - radius, x + radius, y + radius)
        sheen.addColorStop(0.30, css(0xFFFFFF, 0.0))
        sheen.addColorStop(0.42, css(0xFFFFFF, material.gloss * 0.22))
        sheen.addColorStop(0.50, css(0xFFFFFF, 0.0))
        context.fillStyle = sheen
        context.fillRect(x - radius * 1.2, y - radius * 1.2, radius * 2.4, radius * 2.4)
    }
}

private fun canvasOf(width: Double, height: Double): dynamic {
    val canvas = document.createElement("canvas").asDynamic()
    canvas.width = width
    canvas.height = height
    return canvas
}

/**
 * One side of the body with every muscle cut as a gem. The gems are drawn once into a hidden canvas that only changes
 * with the size or the materials; selecting copies it. Nothing is drawn while nothing changes.
 */
internal fun Ui.bodyMap(view: BodyView, materials: Map<MuscleGroup, GemMaterial>, selected: MuscleGroup?, onSelect: (MuscleGroup?) -> Unit) =
    scope("map $view") {
        val canvas = elementRef<Element>()
        var width by state(0.0)
        // Kept as text: what matters is whether any material changed, not whether the map is another object.
        val key = materials.values.joinToString { it.hashCode().toString() } + width
        val gems = remember(key) {
            if (width == 0.0) return@remember null
            val unit = width / BodyFigure.WIDTH
            val hidden = canvasOf(width, width * BodyFigure.HEIGHT / BodyFigure.WIDTH)
            val context = hidden.getContext("2d")
            context.scale(unit, unit)
            context.fillStyle = IronColors.Body.css
            context.fill(BodyFigure.outline)
            BodyFigure.muscles.getValue(view).forEach { (muscle, shape) ->
                drawGem(context, shape.path, shape.cut, materials.getValue(muscle), BodyFigure.WIDTH, BodyFigure.HEIGHT)
            }
            hidden
        }
        effect {
            val measure = {
                // The last notice may arrive when the map is already gone.
                if (canvas.current != null) width = round((canvas.current.clientWidth as Double) * max(1.0, window.devicePixelRatio))
            }
            measure()
            val observer = js("new ResizeObserver(measure)")
            observer.observe(canvas.current)
            ({ observer.disconnect() })
        }
        useLayoutEffect({
            if (gems != null) drawSelection(canvas.current, gems, selected?.let(BodyFigure.muscles.getValue(view)::get)?.path)
            undefined
        }, arrayOf(gems, selected))

        val tap = { event: dynamic ->
            val unit = (canvas.current.clientWidth as Double) / BodyFigure.WIDTH
            val context = canvas.current.getContext("2d")
            onSelect(BodyFigure.muscleAt(context, view, event.offsetX as Double / unit, event.offsetY as Double / unit, TOUCH_TOLERANCE / unit))
        }
        el("div", "figure") {
            el("canvas", null, "ref" to canvas, "onClick" to tap, "role" to "img", "aria-label" to t(if (view == BodyView.FRONT) R.string.body_front else R.string.body_back))
            el("div", "unseen") {
                materials.keys.forEach { muscle -> el("button", null, "type" to "button", "onClick" to { onSelect(muscle) }) { +t(muscle.label) } }
            }
        }
    }

private fun drawSelection(canvas: dynamic, gems: dynamic, path: Path2D?) {
    canvas.width = gems.width
    canvas.height = gems.height
    val context = canvas.getContext("2d")
    if (path == null) return context.drawImage(gems, 0, 0).unsafeCast<Unit>()
    val unit = (gems.width as Double) / BodyFigure.WIDTH
    context.globalAlpha = 0.35
    context.drawImage(gems, 0, 0)
    context.globalAlpha = 1
    context.save()
    context.scale(unit, unit)
    context.clip(path)
    context.scale(1 / unit, 1 / unit)
    context.drawImage(gems, 0, 0)
    context.restore()
    context.scale(unit, unit)
    context.strokeStyle = IronColors.Chalk.css
    context.lineWidth = 1.6
    context.stroke(path)
}

private const val TOUCH_TOLERANCE = 14.0
private const val LOOSE_GEM = "M20,2 L34,9 L38,22 L28,37 L12,37 L2,22 L6,9 Z"
private const val LOOSE_SIZE = 40.0

/** A small loose gem, for legends. */
internal fun Ui.tierGem(tier: Tier) = scope("gem $tier") {
    val canvas = elementRef<Element>()
    useLayoutEffect({
        val context = canvas.current.getContext("2d")
        context.setTransform(LOOSE_PIXELS / LOOSE_SIZE, 0, 0, LOOSE_PIXELS / LOOSE_SIZE, 0, 0)
        val cut = GemCut.of(listOf(LOOSE_GEM), LOOSE_SIZE.toFloat())
        drawGem(context, Path2D(LOOSE_GEM), cut, tierMaterials.getValue(tier), LOOSE_SIZE, LOOSE_SIZE)
        undefined
    }, arrayOf())
    el("canvas", "gem", "ref" to canvas, "width" to LOOSE_PIXELS, "height" to LOOSE_PIXELS, "aria-hidden" to "true")
}

private const val LOOSE_PIXELS = 84.0
