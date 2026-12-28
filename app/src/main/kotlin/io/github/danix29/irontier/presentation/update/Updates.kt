package io.github.danix29.irontier.presentation.update

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.update.UpdateState
import io.github.danix29.irontier.presentation.checkin.appSettingsIntent
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.ToggleRow
import io.github.danix29.irontier.presentation.theme.IronColors

/**
 * Looks for a new version when the app is opened, and lets it install itself when the app is left.
 *
 * @param isIdle whether the app can close now without losing anything. The new version is only announced then, too.
 */
@Composable
fun Updates(isIdle: Boolean, viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val currentIsIdle by rememberUpdatedState(isIdle)
    LifecycleStartEffect(viewModel) {
        viewModel.onShown()
        onStopOrDispose {
            val isLeaving = activity != null && !activity.isChangingConfigurations && activity.isOnTop()
            viewModel.onHidden(currentIsIdle && isLeaving)
        }
    }
    val ready = state as? UpdateState.Ready
    if (isIdle && ready != null) {
        Row(
            Modifier.fillMaxWidth().background(IronColors.Raised).padding(horizontal = ScreenPadding, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.update_ready, ready.version.name), style = MaterialTheme.typography.titleSmall)
                Hint(stringResource(if (ready.installsAlone) R.string.update_ready_alone else R.string.update_ready_tap))
            }
            InstallButton(viewModel)
        }
    }
}

/** A file picker or a settings screen opened from here is still part of this task, and the user is coming back. */
private fun Context.isOnTop(): Boolean =
    getSystemService<ActivityManager>()?.appTasks?.firstOrNull()?.taskInfo?.topActivity?.packageName == packageName

@Composable
private fun InstallButton(viewModel: UpdateViewModel) {
    val context = LocalContext.current
    var asksPermission by rememberSaveable { mutableStateOf(false) }
    QuietButton(stringResource(R.string.update_install), { if (viewModel.isAllowed) viewModel.install() else asksPermission = true })
    if (asksPermission) {
        ConfirmDialog(
            title = stringResource(R.string.update_allow_title),
            text = stringResource(R.string.update_allow_text),
            confirm = stringResource(R.string.update_allow_confirm),
            onConfirm = { openInstallPermission(context) },
            onDismiss = { asksPermission = false },
        )
    }
}

private fun openInstallPermission(context: Context) {
    val app = Uri.fromParts("package", context.packageName, null)
    try {
        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, app))
    } catch (_: ActivityNotFoundException) { // Some manufacturers remove that screen.
        context.startActivity(appSettingsIntent(context))
    }
}

/** Its place in the settings. */
@Composable
fun UpdateSettings(viewModel: UpdateViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isAutomatic by viewModel.isAutomatic.collectAsStateWithLifecycle()
    val isChecking by viewModel.isChecking.collectAsStateWithLifecycle()
    val answer by viewModel.answer.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleRow(stringResource(R.string.update_automatic), stringResource(R.string.update_automatic_detail), isAutomatic, viewModel::setAutomatic)
        val text = when (val current = state) {
            is UpdateState.Downloading -> stringResource(R.string.update_downloading, current.version.name)
            is UpdateState.Ready -> stringResource(R.string.update_ready, current.version.name)
            UpdateState.None -> answer?.let { stringResource(it) }
        }
        Hint(listOfNotNull(stringResource(R.string.update_installed, viewModel.installed.name), text).joinToString(" "))
        if (state !is UpdateState.Ready) {
            QuietButton(stringResource(R.string.update_check), viewModel::check, Modifier.fillMaxWidth(), enabled = !isChecking)
        }
    }
}
