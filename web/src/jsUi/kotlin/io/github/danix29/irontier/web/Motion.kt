package io.github.danix29.irontier.web

import androidx.compose.ui.graphics.Color
import io.github.danix29.irontier.presentation.motion.ChalkCloud
import io.github.danix29.irontier.presentation.motion.RockMesh
import io.github.danix29.irontier.presentation.theme.IronColors
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element

// The motion of the app (presentation/motion), lighter: without the tilt of the phone, which the browser asks permission for.

/** Whether the user has asked the phone to reduce motion. Then nothing floats, flies or shakes. */
internal val isCalm: Boolean get() = window.matchMedia("(prefers-reduced-motion: reduce)").matches

/** Asks for frames only while [draw], given the seconds since the last one, says that there is more to come. */
internal class Loop(private val draw: (Double) -> Boolean) {
    private var frame = 0
    private var last = 0.0

    fun wake() {
        if (frame != 0) return
        last = window.performance.now()
        frame = window.requestAnimationFrame(::next)
    }

    fun stop() {
        window.cancelAnimationFrame(frame)
        frame = 0
    }

    private fun next(now: Double) {
        val seconds = max(0.0, now - last) / 1000
        last = now
        frame = 0
        if (draw(seconds) && frame == 0) frame = window.requestAnimationFrame(::next)
    }
}

/** Moves an element once, from [frames] to what the styles say. Whatever was moving it before gives way. */
internal fun Element.play(millis: Int, vararg frames: Map<String, Any>, easing: String = "cubic-bezier(.2,.9,.25,1)", pseudo: String? = null) {
    if (isCalm) return
    val options = js("({})")
    options.duration = millis
    options.easing = easing
    if (pseudo != null) options.pseudoElement = pseudo
    val steps = frames.map { frame ->
        val step = js("({})")
        frame.forEach { (name, value) -> step[name] = value }
        step
    }
    asDynamic().getAnimations().forEach { animation: dynamic -> animation.cancel() }
    asDynamic().animate(steps.toTypedArray(), options)
}

/** A canvas over the whole window, measured in the pixels of the page. */
internal class Layer(val canvas: dynamic) {
    val context: dynamic = canvas.getContext("2d")
    val width: Double get() = window.innerWidth.toDouble()
    val height: Double get() = window.innerHeight.toDouble()

    fun fit() {
        // More than two pixels per point cannot be told apart here, and costs twice as much.
        val scale = min(window.devicePixelRatio, 2.0)
        canvas.width = width * scale
        canvas.height = height * scale
        context.scale(scale, scale)
    }

    fun clear() {
        context.clearRect(0, 0, width, height)
    }

    /** Gives its memory back. */
    fun release() {
        canvas.width = 0
        canvas.height = 0
    }

    companion object {
        fun of(name: String): Layer {
            val canvas = document.createElement("canvas")
            canvas.className = name
            canvas.setAttribute("aria-hidden", "true")
            document.body!!.appendChild(canvas)
            return Layer(canvas)
        }
    }
}

/** @param corners six numbers per triangle, and three ARGB [colors]. */
internal fun drawTriangles(context: dynamic, corners: FloatArray, colors: IntArray) {
    for (triangle in 0 until corners.size / 6) {
        val color = colors[triangle * 3]
        if (color ushr 24 == 0) continue
        val i = triangle * 6
        context.beginPath()
        context.moveTo(corners[i], corners[i + 1])
        context.lineTo(corners[i + 2], corners[i + 3])
        context.lineTo(corners[i + 4], corners[i + 5])
        context.closePath()
        context.fillStyle = css(color, (color ushr 24) / 255.0)
        context.fill()
    }
}

/** The rock behind every screen. Its light goes softly to where it is called and stops, and with it the drawing. */
internal object Rock {
    private const val SPEED = 5.0
    private val layer by lazy { Layer.of("rock") }
    private var mesh = RockMesh.of(1f, 1f)
    private var edges = Path2D()
    private var colors = IntArray(0)
    private var rgb = IronColors.ChalkMuted.rgb
    private var x = 0.82
    private var y = 0.16
    private var targetX = x
    private var targetY = y
    private var scrolled: dynamic = null
    private var scrolledTo = 0.0

    private val loop = Loop { seconds ->
        val share = 1 - exp(-SPEED * seconds)
        x += (targetX - x) * share
        y += (targetY - y) * share
        val isMoving = abs(targetX - x) + abs(targetY - y) > 0.002
        draw()
        isMoving
    }

    fun start() {
        fit()
        window.addEventListener("resize", { fit() })
        val options = js("({ passive: true, capture: true })")
        val follow = { event: dynamic ->
            if (event.buttons != 0) {
                // Under the tab bar nobody would see it.
                val isOnTabs = event.target.closest != undefined && event.target.closest(".tabs") != null
                moveTo(event.clientX as Double / layer.width, if (isOnTabs) 0.2 else event.clientY as Double / layer.height)
            }
        }
        document.asDynamic().addEventListener("pointerdown", follow, options)
        document.asDynamic().addEventListener("pointermove", follow, options)
        document.asDynamic().addEventListener("scroll", { event: dynamic -> followScroll(event.target) }, options)
        // Safari only shows what is pressed on pages that listen to touches.
        document.asDynamic().addEventListener("touchstart", {}, options)
    }

    fun tint(color: Color) {
        rgb = color.rgb
        loop.wake()
    }

    private fun followScroll(element: dynamic) {
        val now = element.scrollTop.unsafeCast<Double?>() ?: return
        if (element == scrolled && now != scrolledTo) moveTo(targetX, targetY + (now - scrolledTo) / layer.height / 3)
        scrolled = element
        scrolledTo = now
    }

    private fun moveTo(x: Double, y: Double) {
        if (isCalm) return
        targetX = x.coerceIn(0.0, 1.0)
        targetY = y.coerceIn(0.0, 1.0)
        loop.wake()
    }

    private fun fit() {
        layer.fit()
        mesh = RockMesh.of(layer.width.toFloat(), layer.height.toFloat())
        colors = IntArray(mesh.size * 3)
        val c = mesh.corners
        edges = Path2D((0 until mesh.size).joinToString("") { (it * 6).let { i -> "M${c[i]},${c[i + 1]}L${c[i + 2]},${c[i + 3]}L${c[i + 4]},${c[i + 5]}Z" } })
        loop.wake()
    }

    private fun draw() {
        val context = layer.context
        val lightX = x * layer.width
        val lightY = y * layer.height
        layer.clear()
        mesh.paint(lightX.toFloat(), lightY.toFloat(), rgb, colors)
        drawTriangles(context, mesh.corners, colors)
        val glow = context.createRadialGradient(lightX, lightY, 0, lightX, lightY, mesh.reach)
        glow.addColorStop(0, css(rgb, RockMesh.EDGE_OPACITY.toDouble()))
        glow.addColorStop(1, css(rgb, 0.0))
        context.strokeStyle = glow
        context.lineWidth = 0.7
        context.stroke(edges)
    }
}

/** Chalk over the screen. Its canvas only has a size, and frames, while there is some in the air. */
internal object Chalk {
    private val layer by lazy { Layer.of("chalk") }
    private val cloud = ChalkCloud()
    private val loop = Loop { seconds ->
        cloud.step(seconds.toFloat())
        layer.clear()
        drawChalk(layer.context, cloud)
        if (cloud.isSettled) layer.release()
        !cloud.isSettled
    }

    fun puff(x: Double, y: Double, count: Int, force: Float = 1f, isRing: Boolean = false) {
        if (isCalm) return
        if (cloud.isSettled) layer.fit()
        cloud.burst(x.toFloat(), y.toFloat(), count, force, isRing)
        loop.wake()
    }

    /** From the top of the main button, where the thumb is. */
    fun puffFromButton(count: Int, isRing: Boolean = false) {
        val box = document.querySelector(".actions .main")?.getBoundingClientRect() ?: return
        puff(box.left + box.width / 2, box.top, count, isRing = isRing)
    }
}

internal fun drawChalk(context: dynamic, cloud: ChalkCloud) {
    val chalk = IronColors.Chalk.rgb
    cloud.grains.forEach { grain ->
        val color = css(chalk, grain.opacity.toDouble())
        context.fillStyle = color
        if (grain.isPuff) {
            val soft = context.createRadialGradient(grain.x, grain.y, 0, grain.x, grain.y, grain.radius)
            soft.addColorStop(0, color)
            soft.addColorStop(1, css(chalk, 0.0))
            context.fillStyle = soft
        }
        context.beginPath()
        context.arc(grain.x, grain.y, grain.radius, 0, 7)
        context.fill()
    }
}
