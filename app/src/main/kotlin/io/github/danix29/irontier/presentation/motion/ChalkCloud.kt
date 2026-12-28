package io.github.danix29.irontier.presentation.motion

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Chalk in the air: grains that fall and soft puffs that spread. It empties by itself, so it only has to be drawn while
 * something is left. Plain Kotlin, shared with the web app. Distances are density-independent pixels.
 */
internal class ChalkCloud(private val random: Random = Random.Default) {
    class Grain(
        var x: Float,
        var y: Float,
        var speedX: Float,
        var speedY: Float,
        private val size: Float,
        private val density: Float,
        private val lifetime: Float,
        val isPuff: Boolean,
    ) {
        internal var age = 0f
        private val progress get() = min(1f, age / lifetime)
        internal val isGone get() = age >= lifetime
        val opacity: Float get() = density * (1 - progress)
        val radius: Float get() = if (isPuff) size * (1 + 1.6f * progress) else size
    }

    private val alive = ArrayList<Grain>()
    val grains: List<Grain> get() = alive
    val isSettled: Boolean get() = alive.isEmpty()

    /** @param isRing leaves in every direction, as from a blow, instead of upwards. */
    fun burst(x: Float, y: Float, count: Int, force: Float = 1f, isRing: Boolean = false) {
        repeat(min(count, MAX_GRAINS - alive.size)) { index ->
            val angle = if (isRing) index * 2 * PI.toFloat() / count else -PI.toFloat() * random.nextFloat()
            val speed = (if (isRing) 260f else 60f + random.nextFloat() * 260f) * force * (0.7f + random.nextFloat() * 0.5f)
            val isPuff = index % 6 == 0
            alive += Grain(
                x = x + (random.nextFloat() - 0.5f) * (if (isRing) 10f else 50f),
                y = y,
                speedX = cos(angle) * speed,
                speedY = sin(angle) * speed,
                size = if (isPuff) 14f + random.nextFloat() * 20f else 0.6f + random.nextFloat() * 1.9f,
                density = if (isPuff) 0.09f else 0.55f + random.nextFloat() * 0.4f,
                lifetime = if (isPuff) 0.9f else 0.45f + random.nextFloat() * 0.5f,
                isPuff = isPuff,
            )
        }
    }

    fun step(seconds: Float) {
        val time = min(seconds, LONGEST_STEP)
        val drag = exp(-DRAG * time)
        alive.forEach {
            it.age += time
            it.speedX *= drag
            it.speedY = it.speedY * drag + (if (it.isPuff) 0f else GRAVITY * time)
            it.x += it.speedX * time
            it.y += it.speedY * time
        }
        alive.removeAll { it.isGone }
    }

    companion object {
        const val MAX_GRAINS = 240
        private const val DRAG = 3.4f
        private const val GRAVITY = 300f

        /** After a pause the cloud goes on from where it was. */
        private const val LONGEST_STEP = 0.034f
    }
}
