package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.presentation.body.GemMaterial
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.motion.ChalkCloud
import io.github.danix29.irontier.presentation.motion.RankUpScene
import io.github.danix29.irontier.presentation.theme.color
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.browser.window
import org.w3c.dom.Element

/** The same moment as in RankUpMoment.kt: the first touch jumps to the end and the next one closes it. */
internal fun Ui.rankUpMoment(rises: List<RankUp>, onDone: () -> Unit) = scope("moment") {
    val dialog = elementRef<Element>()
    val canvas = elementRef<Element>()
    var isWhole by state(isCalm)
    var isNamed by state(isWhole)
    val movie = remember { Movie(rises.first()) }
    useLayoutEffect({
        dialog.current.showModal()
        dialog.current.focus()
        movie.start(canvas.current, isWhole, { isNamed = true }) { isWhole = true }
        ({ movie.stop() })
    }, arrayOf())
    val cancel = { event: dynamic ->
        event.preventDefault()
        onDone()
    }
    val tap = {
        if (isWhole) {
            onDone()
        } else {
            isWhole = true
            movie.finish()
        }
    }
    el("dialog", "moment${if (isNamed) " named" else ""}${if (isWhole) " whole" else ""}", "ref" to dialog, "tabIndex" to -1, "onCancel" to cancel, "onClick" to tap) {
        el("canvas", null, "ref" to canvas, "aria-hidden" to "true")
        el("div", "names") {
            val rise = rises.first()
            val muscle = t(rise.muscle.label)
            val tier = t(rise.to.label)
            el("h2", null, "style" to "color:${rise.to.color.css}") { +tier }
            text(if (rise.from == Tier.UNRANKED) t(R.string.rank_up_first, muscle, tier) else t(R.string.rank_up, muscle, t(rise.from.label), tier), "title")
            val others = rises.drop(1).map { t(R.string.rank_up_other, t(it.muscle.label), t(it.to.label)) }
            if (others.isNotEmpty()) hint(others.joinToString())
        }
        el("button", "unseen", "type" to "button", "onClick" to { event: dynamic ->
            event.stopPropagation()
            onDone()
        }) { +t(R.string.rank_up_close) }
    }
}

private class Movie(private val rise: RankUp) {
    private val scene = RankUpScene.of(rise.muscle, rise.from, rise.to)
    private val shape = BodyFigure.muscles.getValue(if (scene.isFront) BodyView.FRONT else BodyView.BACK).getValue(rise.muscle).path
    private val corners = FloatArray(scene.cut.size * 6)
    private val colors = IntArray(scene.cut.size * 3)
    private val cloud = ChalkCloud()
    private var layer: Layer? = null
    private var unit = 1.0
    private var old: dynamic = null
    private var new: dynamic = null
    private var time = 0.0
    private var hasBroken = false
    private var onNames = {}
    private var onEnd = {}

    private val loop = Loop { seconds ->
        time = min(RankUpScene.END.toDouble(), time + min(seconds, LONGEST_STEP))
        if (!hasBroken && time >= RankUpScene.BREAK) {
            hasBroken = true
            layer?.let { cloud.burst((it.width / 2).toFloat(), (it.height * CENTER).toFloat(), CHALK, force = 1.7f, isRing = true) }
        }
        cloud.step(seconds.toFloat())
        draw()
        if (time >= NAMES) onNames()
        if (time >= RankUpScene.END) onEnd()
        time < RankUpScene.END || !cloud.isSettled
    }
    private val resize = { _: dynamic -> fit() }

    fun start(canvas: dynamic, isStill: Boolean, onNames: () -> Unit, onEnd: () -> Unit) {
        this.onNames = onNames
        this.onEnd = onEnd
        layer = Layer(canvas)
        if (isStill) skip()
        fit()
        window.addEventListener("resize", resize)
    }

    fun finish() {
        skip()
        loop.wake()
    }

    fun stop() {
        loop.stop()
        window.removeEventListener("resize", resize)
    }

    private fun skip() {
        time = RankUpScene.END.toDouble()
        hasBroken = true
    }

    private fun fit() {
        val layer = layer ?: return
        layer.fit()
        unit = minOf(layer.width * 0.8 / (scene.right - scene.left), layer.height * 0.4 / (scene.bottom - scene.top), LARGEST_UNIT)
        old = picture(scene.old)
        new = picture(scene.new)
        loop.wake()
    }

    private val left get() = scene.left - MARGIN
    private val top get() = scene.top - MARGIN
    private val width get() = scene.right - scene.left + 2 * MARGIN
    private val height get() = scene.bottom - scene.top + 2 * MARGIN

    private fun picture(material: GemMaterial): dynamic {
        val scale = unit * min(window.devicePixelRatio, 2.0)
        val picture = canvasOf(width * scale, height * scale)
        val context = picture.getContext("2d")
        context.scale(scale, scale)
        context.translate(-left, -top)
        drawGem(context, shape, scene.cut, material, BodyFigure.WIDTH, BodyFigure.HEIGHT)
        return picture
    }

    private fun draw() {
        val layer = layer ?: return
        val context = layer.context
        val now = time.toFloat()
        layer.clear()
        if (now >= RankUpScene.BREAK) drawHalo(context, layer, RankUpScene.halo(now).toDouble())
        val shake = RankUpScene.shake(now)
        context.save()
        context.translate(
            layer.width / 2 - BodyFigure.WIDTH / 2 * unit + sin(now * 95) * shake,
            layer.height * CENTER - (scene.top + scene.bottom) / 2 * unit + cos(now * 83) * shake,
        )
        context.scale(unit, unit)
        drawGems(context, now)
        context.restore()
        drawChalk(context, cloud)
    }

    private fun drawGems(context: dynamic, now: Float) {
        if (now < RankUpScene.BREAK) {
            context.globalAlpha = min(1f, now / APPEARING)
            context.drawImage(old, left, top, width, height)
            context.globalAlpha = 1
            return inside(context) { drawCracks(context, now) }
        }
        if (now < RankUpScene.CARVED) {
            scene.shards(now, corners, colors)
            drawTriangles(context, corners, colors)
        }
        val finish = ((now - RankUpScene.CARVED) / APPEARING).coerceIn(0f, 1f)
        if (finish < 1f) {
            scene.facets(now, corners, colors)
            inside(context) { drawTriangles(context, corners, colors) }
        }
        if (finish > 0f) {
            context.globalAlpha = finish
            context.drawImage(new, left, top, width, height)
            context.globalAlpha = 1
        }
        val sweep = RankUpScene.sweep(now)
        if (sweep > 0f && sweep < 1f) inside(context) { drawBand(context, scene.left - 30 + (scene.right - scene.left + 60) * sweep.toDouble(), scene.top.toDouble(), 0.8) }
    }

    private fun inside(context: dynamic, draw: () -> Unit) {
        context.save()
        context.clip(shape)
        draw()
        context.restore()
    }

    private fun drawHalo(context: dynamic, layer: Layer, spread: Double) {
        val radius = layer.width * (0.3 + 0.75 * (1 - (1 - spread).pow(3)))
        val rgb = rise.to.color.rgb
        val halo = context.createRadialGradient(layer.width / 2, layer.height * CENTER, 0, layer.width / 2, layer.height * CENTER, radius)
        halo.addColorStop(0, css(rgb, 0.42 * (1 - spread * 0.55)))
        halo.addColorStop(1, css(rgb, 0.0))
        context.fillStyle = halo
        context.fillRect(0, 0, layer.width, layer.height)
    }

    private fun drawCracks(context: dynamic, now: Float) {
        val cracks = scene.cracks(now).toDouble()
        val c = scene.cut.corners
        context.beginPath()
        (0 until scene.cut.size).filter { scene.isCracked(it, now) }.forEach {
            context.moveTo(c[it * 6], c[it * 6 + 1])
            context.lineTo(c[it * 6 + 4], c[it * 6 + 5])
        }
        context.strokeStyle = css(0xFFFFFF, 0.9 * cracks)
        context.lineWidth = 0.35 + 0.9 * cracks
        context.stroke()
    }

    private companion object {
        const val CENTER = 0.34
        const val CHALK = 70
        const val APPEARING = 0.3f
        const val NAMES = RankUpScene.BREAK + 0.42f
        const val LARGEST_UNIT = 7.0
        const val MARGIN = 2f

        /** After a pause the movie goes on from where it was. */
        const val LONGEST_STEP = 0.05
    }
}
