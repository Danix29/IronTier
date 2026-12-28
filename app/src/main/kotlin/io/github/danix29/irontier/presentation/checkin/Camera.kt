package io.github.danix29.irontier.presentation.checkin

import android.util.Log
import android.util.Size
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

/** Holds the camera only while it is composed. There is no way in from the gallery. */
@Composable
fun CameraPreview(useCase: UseCase, isFront: Boolean, onUnavailable: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var request by remember { mutableStateOf<SurfaceRequest?>(null) }
    val preview = remember { Preview.Builder().build().apply { setSurfaceProvider { request = it } } }
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)

    LaunchedEffect(isFront, owner, useCase) {
        var provider: ProcessCameraProvider? = null
        val lens = if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        try {
            provider = ProcessCameraProvider.awaitInstance(context).apply {
                unbindAll()
                bindToLifecycle(owner, lens, preview, useCase)
            }
            awaitCancellation()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) { // The phone lacks that camera, or its service is broken or taken.
            Log.w("CameraPreview", "camera unavailable", error)
            currentOnUnavailable()
        } finally {
            provider?.unbindAll()
            request = null // Its surface belongs to the camera just closed.
        }
    }
    request?.let { CameraXViewfinder(it, modifier) }
}

fun checkInCapture(): ImageCapture = ImageCapture.Builder()
    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
    .setResolutionSelector(
        ResolutionSelector.Builder()
            .setResolutionStrategy(
                ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER),
            )
            .build(),
    )
    .build()

/** The photo goes straight from the sensor to memory. Both callbacks arrive on [executor]. */
fun ImageCapture.shoot(executor: Executor, onPhoto: (jpeg: ByteArray, rotationDegrees: Int) -> Unit, onError: () -> Unit) {
    takePicture(
        executor,
        object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val (jpeg, rotationDegrees) = image.use { photo ->
                    val buffer = photo.planes[0].buffer
                    ByteArray(buffer.remaining()).also(buffer::get) to photo.imageInfo.rotationDegrees
                }
                onPhoto(jpeg, rotationDegrees)
            }

            override fun onError(exception: ImageCaptureException) {
                Log.w("CameraPreview", "capture failed", exception)
                onError()
            }
        },
    )
}
