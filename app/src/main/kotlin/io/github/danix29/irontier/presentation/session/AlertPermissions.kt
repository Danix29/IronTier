package io.github.danix29.irontier.presentation.session

import android.Manifest
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.AlarmManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.danix29.irontier.R
import io.github.danix29.irontier.presentation.checkin.appSettingsIntent
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import kotlinx.coroutines.launch

/** Without this permission the rest alert still vibrates, but nothing is shown while the app is hidden. */
@Composable
fun NotificationPermissionRequest() {
    val context = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canNotify(context)) {
            request.launch(Manifest.permission.POST_NOTIFICATIONS) // Android stops showing it after two refusals.
        }
    }
}

/** Shown only while the rest alert could arrive late. */
@Composable
fun ExactAlarmNotice() {
    val context = LocalContext.current
    var canBeExact by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        canBeExact = canScheduleExactAlarms(context)
        onPauseOrDispose {}
    }
    if (!canBeExact) {
        Panel {
            Text(stringResource(R.string.exact_alarm_title), style = MaterialTheme.typography.titleSmall)
            Hint(stringResource(R.string.exact_alarm_text))
            QuietButton(
                stringResource(R.string.exact_alarm_allow),
                { openExactAlarmSettings(context) },
                Modifier.fillMaxWidth().padding(top = 12.dp),
            )
        }
    }
}

fun canScheduleExactAlarms(context: Context): Boolean =
    context.getSystemService<AlarmManager>()?.let(AlarmManagerCompat::canScheduleExactAlarms) ?: false

fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val packageUri = Uri.fromParts("package", context.packageName, null)
    try {
        context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri))
    } catch (_: ActivityNotFoundException) { // Some manufacturers remove that screen.
        context.startActivity(appSettingsIntent(context))
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun canNotify(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
