package io.github.danix29.irontier.web

import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The end of the rest: a sound and, until then, the screen on, because browsers do not let a hidden page warn of
 * anything. Nothing runs while there is no rest.
 */
internal object RestAlert {
    private var audio: dynamic = null
    private var timer = 0
    private var wakeLock: dynamic = null
    private var isAwakeWanted = false

    /** Has to be called from a touch. */
    fun unlock() {
        if (audio == null) {
            if (window.asDynamic().AudioContext == undefined) return
            audio = js("new AudioContext()")
        }
        if (audio.state != "running") ignoringRefusal(audio.resume())
    }

    fun start(graph: Graph) {
        uiScope.launch {
            combine(graph.rest.rest, graph.store.settings) { rest, settings -> rest to settings.restSound }.collect { (rest, hasSound) ->
                window.clearTimeout(timer)
                val left = rest?.remaining(graph.clock.instant())?.toMillis() ?: 0
                keepAwake(left > 0)
                if (left <= 0 || rest == null) return@collect sleep()
                timer = window.setTimeout({
                    keepAwake(false)
                    // A page that was asleep finds out late: the moment has passed.
                    val delay = graph.clock.instant().toEpochMilli() - rest.endsAt.toEpochMilli()
                    if (hasSound && delay < LATE_MS) beep()
                }, left.toInt())
            }
        }
        // The browser turns it off by itself whenever the page is hidden.
        document.addEventListener("visibilitychange", { if (isAwakeWanted) requestWakeLock() })
    }

    private fun beep() {
        if (audio == null || audio.state != "running") return
        val now = audio.currentTime as Double
        listOf(0.0, 0.25, 0.5).forEach { offset ->
            val tone = audio.createOscillator()
            val volume = audio.createGain()
            tone.frequency.value = 880
            volume.gain.setValueAtTime(0.4, now + offset)
            volume.gain.exponentialRampToValueAtTime(0.001, now + offset + 0.18)
            tone.connect(volume)
            volume.connect(audio.destination)
            tone.start(now + offset)
            tone.stop(now + offset + 0.2)
        }
        window.setTimeout({ if (!isAwakeWanted) sleep() }, 1000)
    }

    /** An idle audio context keeps the audio hardware on. */
    private fun sleep() {
        if (audio != null && audio.state == "running") ignoringRefusal(audio.suspend())
    }

    private fun keepAwake(isWanted: Boolean) {
        isAwakeWanted = isWanted
        if (isWanted) return requestWakeLock()
        val lock = wakeLock ?: return
        wakeLock = null
        ignoringRefusal(lock.release())
    }

    private fun requestWakeLock() {
        val api = window.navigator.asDynamic().wakeLock
        if (api == undefined || document.asDynamic().hidden as Boolean) return
        if (wakeLock != null && !(wakeLock.released as Boolean)) return
        ignoringRefusal(
            api.request("screen").then { lock: dynamic ->
                wakeLock = lock
                if (!isAwakeWanted) keepAwake(false)
            },
        )
    }

    /** With low battery or without permission the rest goes on without these comforts. */
    private fun ignoringRefusal(promise: dynamic) {
        promise.catch { error: dynamic -> console.info("not available", error) }
    }

    private const val LATE_MS = 2000
}
