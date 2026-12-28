package io.github.danix29.irontier.presentation.checkin

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.gym.OccupancyLevel
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.PanelShape
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.ScreenHeader
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.ToggleRow
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor

private val Permissions = arrayOf(
    Manifest.permission.CAMERA,
    Manifest.permission.ACCESS_FINE_LOCATION,
    Manifest.permission.ACCESS_COARSE_LOCATION,
)

fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

@Composable
fun CheckInRoute(onBack: () -> Unit, onStarted: () -> Unit, viewModel: CheckInViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    var hasPermissions by remember { mutableStateOf(false) }
    var wasAsked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { wasAsked = true }
    // Also covers coming back from the system settings.
    LifecycleResumeEffect(wasAsked) {
        hasPermissions = context.isGranted(Manifest.permission.CAMERA) &&
            context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        onPauseOrDispose {}
    }
    LaunchedEffect(state) { if (state == CheckInState.Started) onStarted() }

    if (!hasPermissions) {
        PermissionScreen(
            wasAsked = wasAsked,
            onRequest = { request.launch(Permissions) },
            onOpenSettings = { context.startActivity(appSettingsIntent(context)) },
            onBack = onBack,
        )
        return
    }
    CheckInScreen(state, viewModel, onBack)
}

fun appSettingsIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

@Composable
fun PermissionScreen(wasAsked: Boolean, onRequest: () -> Unit, onOpenSettings: () -> Unit, onBack: () -> Unit) {
    IronScreen(
        title = stringResource(R.string.check_in),
        onBack = onBack,
        actions = {
            if (wasAsked) QuietButton(stringResource(R.string.open_settings), onOpenSettings, Modifier.fillMaxWidth())
            MainButton(stringResource(R.string.permission_request), onRequest)
        },
    ) {
        item { Text(stringResource(R.string.permission_why), style = MaterialTheme.typography.bodyLarge) }
        item { Hint(stringResource(R.string.permission_privacy)) }
        if (wasAsked) item { Hint(stringResource(R.string.permission_denied), color = IronColors.Error) }
    }
}

@Composable
private fun CheckInScreen(state: CheckInState, viewModel: CheckInViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val capture = remember { checkInCapture() }
    var isFront by rememberSaveable { mutableStateOf(false) }
    val shoot = {
        viewModel.onCaptureStarted()
        // Copying several megabytes would freeze the screen.
        capture.shoot(Dispatchers.IO.asExecutor(), viewModel::onPhoto, viewModel::onCaptureFailed)
    }

    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        ScreenHeader(stringResource(R.string.check_in), onBack) {
            if (state == CheckInState.Framing) {
                IconAction(IronIcons.FlipCamera, stringResource(R.string.flip_camera), { isFront = !isFront })
            }
        }
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = ScreenPadding, vertical = 8.dp)
                .clip(PanelShape)
                .background(IronColors.Raised),
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                is CheckInState.Verified -> CheckInPhoto(state.photo)
                CheckInState.Framing, CheckInState.Capturing ->
                    CameraPreview(capture, isFront, viewModel::onCaptureFailed, Modifier.fillMaxSize())
                else -> Unit
            }
            if (state == CheckInState.Capturing || state == CheckInState.Working) {
                Loading(Modifier.background(IronColors.Black.copy(alpha = 0.6f)))
            }
        }
        CheckInActions(state, shoot, viewModel::start, viewModel::retry)
    }
}

@Composable
private fun CheckInPhoto(webp: ByteArray) {
    val image = remember(webp) { BitmapFactory.decodeByteArray(webp, 0, webp.size)?.asImageBitmap() } ?: return
    Image(image, stringResource(R.string.check_in_photo), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

/** Text and buttons under the camera, for every step of the check-in. */
@Composable
fun CheckInActions(state: CheckInState, onShoot: () -> Unit, onStart: (saveGym: Boolean, crowd: OccupancyLevel?) -> Unit, onRetry: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        when (state) {
            CheckInState.Framing -> {
                Hint(stringResource(R.string.check_in_hint))
                MainButton(stringResource(R.string.check_in_shoot), onShoot)
            }
            CheckInState.Capturing, CheckInState.Working, CheckInState.Started -> {
                Hint(stringResource(R.string.check_in_working))
                MainButton(stringResource(R.string.check_in_shoot), {}, enabled = false)
            }
            is CheckInState.Verified -> {
                var saveGym by rememberSaveable { mutableStateOf(false) }
                var crowd by rememberSaveable { mutableStateOf<OccupancyLevel?>(null) }
                if (state.distanceMeters == null) {
                    Text(stringResource(R.string.check_in_verified), style = MaterialTheme.typography.titleMedium)
                    ToggleRow(
                        stringResource(R.string.save_gym),
                        stringResource(R.string.save_gym_detail),
                        saveGym,
                        { saveGym = it },
                    )
                } else {
                    val meters = state.distanceMeters.roundToInt()
                    Text(
                        stringResource(R.string.check_in_verified_at, formatWhole(meters)),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Hint(stringResource(R.string.crowd_ask))
                Choices(
                    OccupancyLevel.entries,
                    { it == crowd },
                    { stringResource(it.label) },
                    { crowd = if (crowd == it) null else it },
                )
                MainButton(stringResource(R.string.start), { onStart(state.distanceMeters == null && saveGym, crowd) })
            }
            is CheckInState.Rejected -> {
                Text(rejectionText(state.reason), style = MaterialTheme.typography.bodyLarge)
                if (state.reason == Rejection.LocationDisabled) {
                    QuietButton(
                        stringResource(R.string.enable_location),
                        { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                        Modifier.fillMaxWidth(),
                    )
                }
                MainButton(stringResource(R.string.retry), onRetry)
            }
        }
    }
}

@Composable
private fun rejectionText(reason: Rejection): String = when (reason) {
    Rejection.NoPermission -> stringResource(R.string.permission_denied)
    Rejection.LocationDisabled -> stringResource(R.string.reject_disabled)
    Rejection.NoLocation -> stringResource(R.string.reject_no_location)
    Rejection.MockLocation -> stringResource(R.string.reject_mock)
    Rejection.StaleLocation -> stringResource(R.string.reject_stale)
    Rejection.LowAccuracy -> stringResource(R.string.reject_accuracy)
    Rejection.PhotoFailed -> stringResource(R.string.reject_photo)
    Rejection.NotStarted -> stringResource(R.string.reject_not_started)
    is Rejection.TooFar -> stringResource(R.string.reject_too_far, distanceText(reason.distanceMeters))
}

@Composable
private fun distanceText(meters: Double): String =
    if (meters < 1000) {
        stringResource(R.string.meters, formatWhole(meters.roundToInt()))
    } else {
        stringResource(R.string.kilometers, formatDecimal((meters / 100).roundToInt() / 10.0))
    }
