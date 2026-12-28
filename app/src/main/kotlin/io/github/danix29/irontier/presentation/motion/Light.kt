package io.github.danix29.irontier.presentation.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.toSize
import androidx.compose.runtime.setValue
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.hypot
import kotlinx.coroutines.flow.collectLatest

/**
 * The only light of the app. It goes softly to wherever it is called and stops there, so what it lights is only drawn
 * again while it moves.
 */
@Stable
internal class LightSource {
    private var size by mutableStateOf(Size.Zero)
    private var target by mutableStateOf(START)
    private val place = Animatable(START, Offset.VectorConverter, visibilityThreshold = Offset(CLOSE_ENOUGH, CLOSE_ENOUGH))

    /** In pixels of the window. Reading it while drawing draws again whenever it moves. */
    val position: Offset get() = Offset(place.value.x * size.width, place.value.y * size.height)

    /** @param x share of the width, from 0 to 1, as [y] is of the height. */
    fun moveTo(x: Float, y: Float) {
        target = Offset(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }

    suspend fun shine() = snapshotFlow { target }.collectLatest {
        place.animateTo(it, spring(dampingRatio = 0.8f, stiffness = 46f, visibilityThreshold = Offset(CLOSE_ENOUGH, CLOSE_ENOUGH)))
    }

    /** Follows the finger and what a scroll moves by itself, without taking anything from whoever is touched. */
    fun followedBy(modifier: Modifier): Modifier = modifier
        .onSizeChanged { size = it.toSize() }
        .nestedScroll(object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.SideEffect && size.height > 0) moveTo(target.x, target.y + consumed.y / size.height / 3)
                return Offset.Zero
            }
        })
        .pointerInput(this) {
            awaitPointerEventScope {
                while (true) {
                    val touch = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed } ?: continue
                    moveTo(touch.position.x / size.width, touch.position.y / size.height)
                }
            }
        }

    private companion object {
        val START = Offset(0.82f, 0.16f)
        const val CLOSE_ENOUGH = 0.002f
    }
}

internal val LocalLight = staticCompositionLocalOf { LightSource() }

/** Turns how the phone is held into where the light is. Small movements of the hand do not count. */
internal class Tilt {
    private var start: Offset? = null
    private var last = Offset.Zero

    /** @return where the light goes, or null when the phone has barely moved. The numbers are those of the gravity sensor. */
    fun read(x: Float, y: Float, z: Float): Offset? {
        val gravity = hypot(hypot(x, y), z)
        if (gravity < WEAKEST) return null
        val now = Offset(x / gravity, y / gravity)
        val from = start
        if (from == null) {
            start = now
            last = now
            return null
        }
        if ((now - last).getDistance() < THRESHOLD) return null
        last = now
        return Offset(0.5f - (now.x - from.x) * REACH, 0.3f + (now.y - from.y) * REACH)
    }

    private companion object {
        /** In free fall there is no up or down. */
        const val WEAKEST = 3f

        /** Sine of four degrees. */
        const val THRESHOLD = 0.07f
        const val REACH = 1.4f
    }
}

/** While it is on screen, tilting the phone moves the light. */
@Composable
internal fun TiltedLight() {
    if (LocalCalm.current) return
    val light = LocalLight.current
    val context = LocalContext.current
    LifecycleResumeEffect(light) {
        val sensors = context.getSystemService<SensorManager>()
        val gravity = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val tilt = Tilt()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val (x, y, z) = event.values
                tilt.read(x, y, z)?.let { light.moveTo(it.x, it.y) }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (gravity != null) sensors.registerListener(listener, gravity, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { sensors?.unregisterListener(listener) }
    }
}
