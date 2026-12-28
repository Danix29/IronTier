package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.setText
import java.time.Duration
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element

/** The record falls like a stamp and leaves by itself. Touches go through it: the next set never waits. */
internal fun Ui.recordStamp(set: PerformedSet, onEnd: () -> Unit) = scope("record ${set.completedAt}") {
    val stamp = elementRef<Element>()
    useLayoutEffect({
        val blow = window.setTimeout({
            val box = stamp.current.firstElementChild.getBoundingClientRect()
            Chalk.puff(box.left + box.width / 2, box.top + box.height / 2, RECORD_CHALK, force = 2f, isRing = true)
            document.querySelector(".screen > .page")?.play(300, *listOf(0, -9, 7, -5, 3, 0).map { mapOf("translate" to "${it}px 0") }.toTypedArray(), easing = "linear")
        }, BLOW_MILLIS)
        val end = window.setTimeout(onEnd, RECORD_MILLIS)
        ({
            window.clearTimeout(blow)
            window.clearTimeout(end)
        })
    }, arrayOf())
    el("div", "record", "ref" to stamp, "role" to "status") {
        text(setText(set))
        text(t(R.string.record))
    }
}

/** Time left inside a ring that empties once per second, and beats with the last ones. */
internal fun Ui.restRing(remaining: Duration, total: Duration) = scope("ring") {
    val ring = elementRef<Element>()
    val seconds = (remaining.toMillis() + 999) / 1000
    effect(seconds) {
        if (seconds in 1..3) ring.current.unsafeCast<Element>().play(420, mapOf("scale" to 1), mapOf("scale" to 1.13, "offset" to 0.3), mapOf("scale" to 1))
        null
    }
    el("div", "ring", "ref" to ring) {
        el("svg", null, "viewBox" to "0 0 112 112", "aria-hidden" to "true") {
            val spent = 1 - (remaining.toMillis().toDouble() / total.toMillis().coerceAtLeast(1)).coerceIn(0.0, 1.0)
            el("circle", null, "cx" to 56, "cy" to 56, "r" to 52.5)
            el("circle", "left", "cx" to 56, "cy" to 56, "r" to 52.5, "pathLength" to 1, "style" to "stroke-dashoffset:$spent")
        }
        el("p", null, "role" to "timer") { +formatCountdown(remaining) }
    }
}

internal const val SET_CHALK = 46
internal const val REST_CHALK = 44
private const val RECORD_CHALK = 110
private const val BLOW_MILLIS = 225
private const val RECORD_MILLIS = 1750
