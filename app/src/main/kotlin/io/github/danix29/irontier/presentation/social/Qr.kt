package io.github.danix29.irontier.presentation.social

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.QRCodeWriter
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.checkin.CameraPreview
import io.github.danix29.irontier.presentation.checkin.appSettingsIntent
import io.github.danix29.irontier.presentation.checkin.isGranted
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.PanelShape
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.theme.IronColors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

/** One module per cell, with the quiet border that readers need. */
internal fun qrMatrix(text: String): BitMatrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0)

/** Dark on light even in this app: many readers do not understand inverted codes. */
@Composable
fun QrImage(text: String, description: String, modifier: Modifier = Modifier) {
    val matrix = remember(text) { qrMatrix(text) }
    Canvas(modifier.aspectRatio(1f).clip(PanelShape).semantics { contentDescription = description }) {
        drawRect(IronColors.Chalk)
        val cell = size.width / matrix.width
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            // Slightly larger than the cell, so no seams appear between them.
            if (matrix.get(x, y)) drawRect(IronColors.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

/** Text of the QR in a grayscale image, or null. Everything happens on the phone. */
internal fun readQr(luminance: ByteArray, rowStride: Int, width: Int, height: Int): String? {
    return try {
        val source = PlanarYUVLuminanceSource(luminance, rowStride, height, 0, 0, width, height, false)
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
    } catch (_: ReaderException) { // Most frames have no code.
        null
    } catch (_: RuntimeException) { // A strange frame of a strange camera. The next one will do.
        null
    }
}

private fun ImageProxy.readQr(): String? {
    val plane = planes[0]
    val bytes = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
    // The last row may come without its padding.
    val padded = if (bytes.size < plane.rowStride * height) bytes.copyOf(plane.rowStride * height) else bytes
    return readQr(padded, plane.rowStride, width, height)
}

/** Asks for the camera if needed and calls [onRead] with the first code that [parse] understands. */
@Composable
fun <T : Any> QrScanner(title: String, parse: (String) -> T?, onRead: (T) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(context.isGranted(Manifest.permission.CAMERA)) }
    var wasAsked by rememberSaveable { mutableStateOf(false) }
    var isBroken by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { wasAsked = true }
    LifecycleResumeEffect(wasAsked) {
        hasPermission = context.isGranted(Manifest.permission.CAMERA)
        onPauseOrDispose {}
    }
    if (!hasPermission || isBroken) {
        IronScreen(
            title = title,
            onBack = onBack,
            actions = {
                if (!isBroken) {
                    if (wasAsked) {
                        QuietButton(
                            stringResource(R.string.open_settings),
                            { context.startActivity(appSettingsIntent(context)) },
                            Modifier.fillMaxWidth(),
                        )
                    }
                    MainButton(stringResource(R.string.permission_request), { request.launch(Manifest.permission.CAMERA) })
                }
            },
        ) {
            item {
                Text(
                    stringResource(if (isBroken) R.string.scan_failed else R.string.scan_permission),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        return
    }
    IronScreen(title = title, onBack = onBack) {
        item {
            Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(PanelShape)) {
                CameraPreview(rememberQrAnalysis(parse, onRead), isFront = false, { isBroken = true }, Modifier.fillMaxSize())
            }
        }
        item { Hint(stringResource(R.string.scan_permission)) }
    }
}

@Composable
private fun <T : Any> rememberQrAnalysis(parse: (String) -> T?, onRead: (T) -> Unit): ImageAnalysis {
    val main = ContextCompat.getMainExecutor(LocalContext.current)
    val currentParse by rememberUpdatedState(parse)
    val currentOnRead by rememberUpdatedState(onRead)
    val isDone = remember { AtomicBoolean() }
    val analysis = remember {
        // One frame at a time on the shared threads: nothing to shut down while CameraX may still send the last one.
        val executor = Dispatchers.Default.limitedParallelism(1).asExecutor()
        ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().apply {
            setAnalyzer(executor) { image ->
                val text = image.use { if (isDone.get()) null else it.readQr() }
                if (text != null) {
                    main.execute {
                        val value = if (isDone.get()) null else currentParse(text)
                        if (value != null && isDone.compareAndSet(false, true)) currentOnRead(value)
                    }
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            isDone.set(true) // A code read while leaving must not navigate from the next screen.
            analysis.clearAnalyzer()
        }
    }
    return analysis
}
