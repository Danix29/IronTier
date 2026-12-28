package io.github.danix29.irontier.presentation.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.settings.TrainingSettings
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Choices
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.ToggleRow
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.session.canScheduleExactAlarms
import io.github.danix29.irontier.presentation.session.openExactAlarmSettings
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.update.UpdateSettings
import kotlinx.coroutines.launch

class SettingsNavigation(
    val profile: () -> Unit = {},
    val marks: () -> Unit = {},
    val gym: () -> Unit = {},
    val customExercises: () -> Unit = {},
    val checkIns: () -> Unit = {},
    val online: () -> Unit = {},
    val shareApp: () -> Unit = {},
)

@Composable
fun SettingsRoute(navigation: SettingsNavigation, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    val context = LocalContext.current
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    var toImport by remember { mutableStateOf<Uri?>(null) }
    val exportJson = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(viewModel::exportBackup) }
    val exportCsv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { it?.let(viewModel::exportCsv) }
    val exportDiary = rememberLauncherForActivityResult(CreateDocument("text/csv")) { it?.let(viewModel::exportDiary) }
    // File managers often do not recognize JSON, so any type can be chosen; the content is checked when reading it.
    val import = rememberLauncherForActivityResult(OpenDocument()) { toImport = it }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val text = message.count?.let { resources.getString(message.text, it) } ?: resources.getString(message.text)
            snackbar.showSnackbar(text)
        }
    }
    var isExact by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        isExact = canScheduleExactAlarms(context)
        onPauseOrDispose {}
    }

    Box {
        SettingsScreen(
            state = current,
            isExactAlarmAllowed = isExact,
            isBusy = isBusy,
            navigation = navigation,
            onChange = viewModel::save,
            onForgetGym = viewModel::forgetGym,
            onAllowExactAlarm = { openExactAlarmSettings(context) },
            onExportJson = { exportJson.launch(viewModel.fileName("json")) },
            onExportCsv = { exportCsv.launch(viewModel.fileName("csv")) },
            onExportDiary = { exportDiary.launch(viewModel.fileName("comidas.csv")) },
            onImport = { import.launch(arrayOf("*/*")) },
            updates = { UpdateSettings() },
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
            Snackbar(it, containerColor = IronColors.Chalk, contentColor = IronColors.Black, shape = ButtonShape)
        }
    }
    toImport?.let { uri ->
        ConfirmDialog(
            title = stringResource(R.string.import_title),
            text = stringResource(R.string.import_text),
            confirm = stringResource(R.string.import_confirm),
            onConfirm = { viewModel.importBackup(uri) },
            onDismiss = { toImport = null },
            isDestructive = true,
        )
    }
}

@Composable
fun SettingsScreen(
    state: SettingsState,
    isExactAlarmAllowed: Boolean,
    isBusy: Boolean,
    navigation: SettingsNavigation,
    onChange: (TrainingSettings) -> Unit,
    onForgetGym: () -> Unit,
    onAllowExactAlarm: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onExportDiary: () -> Unit,
    onImport: () -> Unit,
    updates: @Composable () -> Unit = {},
) {
    val settings = state.settings
    IronScreen(title = stringResource(R.string.nav_settings), isTopLevel = true) {
        item { LinkRow(stringResource(R.string.profile), stringResource(R.string.profile_detail), navigation.profile) }
        item { LinkRow(stringResource(R.string.marks), stringResource(R.string.marks_detail), navigation.marks) }
        item { LinkRow(stringResource(R.string.gyms), stringResource(R.string.gyms_detail), navigation.gym) }
        item {
            LinkRow(
                stringResource(R.string.custom_exercises),
                stringResource(R.string.custom_exercises_detail),
                navigation.customExercises,
            )
        }
        item { LinkRow(stringResource(R.string.check_ins), stringResource(R.string.check_ins_detail), navigation.checkIns) }
        item { LinkRow(stringResource(R.string.online), stringResource(R.string.online_detail), navigation.online) }
        item { LinkRow(stringResource(R.string.share_app), stringResource(R.string.share_app_row), navigation.shareApp) }

        item { SectionTitle(stringResource(R.string.usual_gym)) }
        item { Hint(stringResource(if (state.hasGym) R.string.gym_saved else R.string.gym_missing)) }
        if (state.hasGym) item { QuietButton(stringResource(R.string.gym_forget), onForgetGym, Modifier.fillMaxWidth()) }

        item { SectionTitle(stringResource(R.string.available_equipment)) }
        item {
            Choices(
                Equipment.entries,
                { it in settings.equipment },
                { stringResource(it.label) },
                {
                    val equipment = if (it in settings.equipment) settings.equipment - it else settings.equipment + it
                    onChange(settings.copy(equipment = equipment))
                },
            )
        }

        item { SectionTitle(stringResource(R.string.rest_alert)) }
        item {
            ToggleRow(
                stringResource(R.string.vibration),
                null,
                settings.restVibration,
                { onChange(settings.copy(restVibration = it)) },
            )
            ToggleRow(
                stringResource(R.string.sound),
                stringResource(R.string.sound_detail),
                settings.restSound,
                { onChange(settings.copy(restSound = it)) },
            )
        }
        if (!isExactAlarmAllowed) {
            item { Hint(stringResource(R.string.exact_alarm_text)) }
            item { QuietButton(stringResource(R.string.exact_alarm_allow), onAllowExactAlarm, Modifier.fillMaxWidth()) }
        }

        item { SectionTitle(stringResource(R.string.updates)) }
        item { updates() }

        item { SectionTitle(stringResource(R.string.data)) }
        item { Hint(stringResource(R.string.data_detail)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuietButton(stringResource(R.string.export_json), onExportJson, Modifier.fillMaxWidth(), enabled = !isBusy)
                QuietButton(stringResource(R.string.import_json), onImport, Modifier.fillMaxWidth(), enabled = !isBusy)
                QuietButton(stringResource(R.string.export_csv), onExportCsv, Modifier.fillMaxWidth(), enabled = !isBusy)
                QuietButton(stringResource(R.string.export_diary), onExportDiary, Modifier.fillMaxWidth(), enabled = !isBusy)
            }
        }
    }
}

@Composable
private fun LinkRow(title: String, detail: String, onClick: () -> Unit) {
    Panel(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Hint(detail)
            }
            Icon(IronIcons.Forward, contentDescription = null, tint = IronColors.ChalkMuted)
        }
    }
}
