package io.github.danix29.irontier.presentation.social

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.getSystemService
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.domain.social.SocialError
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.domain.social.SocialPrivacy
import io.github.danix29.irontier.domain.social.visibleName
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.ToggleRow
import io.github.danix29.irontier.presentation.components.forgetPhotos
import io.github.danix29.irontier.presentation.theme.IronColors
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** @property account null while online mode is off. */
data class OnlineState(val account: SocialAccount?, val privacy: SocialPrivacy)

@HiltViewModel
class OnlineViewModel @Inject constructor(private val repository: SocialAccountRepository) : SocialViewModel() {
    val state: StateFlow<OnlineState?> = combine(repository.account, repository.privacy, ::OnlineState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val mutableKey = MutableStateFlow<String?>(null)

    /** Null while hidden. */
    val recoveryKey: StateFlow<String?> = mutableKey.asStateFlow()

    /** The switches do not wait for each other: the phone obeys at once and the server gets the last ones. */
    fun save(privacy: SocialPrivacy) = launchExplained {
        try {
            repository.save(privacy)
        } catch (error: SocialException) {
            if (error.error !in WAITING) throw error
            say(R.string.privacy_pending)
        }
    }

    fun rename(name: String) = attempt(R.string.name_saved) { repository.rename(name) }

    fun showKey() = attempt { mutableKey.value = repository.recoveryKey().text }

    fun hideKey() {
        mutableKey.value = null
    }

    fun leave() = attempt(R.string.leave_done) {
        repository.leave()
        hideKey()
        forgetPhotos()
    }

    private companion object {
        val WAITING = setOf(SocialError.OFFLINE, SocialError.UNAVAILABLE, SocialError.TOO_MANY_REQUESTS)
    }
}

class OnlineActions(
    val save: (SocialPrivacy) -> Unit = {},
    val rename: (String) -> Unit = {},
    val showKey: () -> Unit = {},
    val hideKey: () -> Unit = {},
    val leave: () -> Unit = {},
)

@Composable
fun OnlineRoute(onBack: () -> Unit, viewModel: OnlineViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val key by viewModel.recoveryKey.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    val actions = remember(viewModel) {
        OnlineActions(viewModel::save, viewModel::rename, viewModel::showKey, viewModel::hideKey, viewModel::leave)
    }
    if (key != null) HideFromScreenshots()
    WithMessages(viewModel.messages) { OnlineScreen(current, isBusy, key, actions, onBack) }
}

@Composable
fun OnlineScreen(state: OnlineState, isBusy: Boolean, recoveryKey: String?, actions: OnlineActions, onBack: () -> Unit) {
    var isLeaving by rememberSaveable { mutableStateOf(false) }
    IronScreen(Modifier.imePadding(), title = stringResource(R.string.online), onBack = onBack) {
        val account = state.account
        if (account == null) {
            item { Hint(stringResource(R.string.online_off)) }
            return@IronScreen
        }
        item { SectionTitle(stringResource(R.string.privacy)) }
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { PrivacyToggles(state.privacy, actions.save) } }
        item { SectionTitle(stringResource(R.string.online_name)) }
        item { NameEditor(account.name, isBusy, actions.rename) }
        item { SectionTitle(stringResource(R.string.recovery_key)) }
        item { Hint(stringResource(R.string.recovery_key_detail)) }
        item {
            if (recoveryKey == null) {
                QuietButton(stringResource(R.string.recovery_key_show), actions.showKey, Modifier.fillMaxWidth(), enabled = !isBusy)
            } else {
                KeyPanel(recoveryKey, actions.hideKey)
            }
        }
        item {
            QuietButton(
                stringResource(R.string.leave_online),
                { isLeaving = true },
                Modifier.fillMaxWidth().padding(top = 24.dp),
                enabled = !isBusy,
                color = IronColors.Error,
            )
        }
    }
    if (isLeaving) {
        ConfirmDialog(
            title = stringResource(R.string.leave_title),
            text = stringResource(R.string.leave_text),
            confirm = stringResource(R.string.leave_online),
            onConfirm = actions.leave,
            onDismiss = { isLeaving = false },
            isDestructive = true,
        )
    }
}

@Composable
private fun PrivacyToggles(privacy: SocialPrivacy, onSave: (SocialPrivacy) -> Unit) {
    ToggleRow(
        stringResource(R.string.hide_body_weight),
        stringResource(R.string.hide_body_weight_detail),
        privacy.hideBodyWeight,
        { onSave(privacy.copy(hideBodyWeight = it)) },
    )
    ToggleRow(
        stringResource(R.string.hide_location),
        stringResource(R.string.hide_location_detail),
        privacy.hideLocation,
        { onSave(privacy.copy(hideLocation = it)) },
    )
    ToggleRow(
        stringResource(R.string.share_photos),
        stringResource(R.string.share_photos_detail),
        privacy.sharePhotos,
        { onSave(privacy.copy(sharePhotos = it)) },
    )
    ToggleRow(
        stringResource(R.string.invisible_mode),
        stringResource(R.string.invisible_mode_detail),
        privacy.invisible,
        { onSave(privacy.copy(invisible = it)) },
    )
}

@Composable
private fun NameEditor(saved: String, isBusy: Boolean, onRename: (String) -> Unit) {
    var name by rememberSaveable(saved) { mutableStateOf(saved) }
    NameField(name, stringResource(R.string.circle_name), { name = it })
    val visible = visibleName(name)
    if (visible != saved && visible.isNotEmpty()) {
        QuietButton(
            stringResource(R.string.save),
            { onRename(visible) },
            Modifier.fillMaxWidth().padding(top = 8.dp),
            enabled = !isBusy,
        )
    }
}

@Composable
private fun KeyPanel(key: String, onHide: () -> Unit) {
    val context = LocalContext.current
    Panel {
        Text(key.replace('-', ' '), style = MaterialTheme.typography.headlineSmall)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuietButton(stringResource(R.string.recovery_key_hide), onHide, Modifier.weight(1f))
            QuietButton(stringResource(R.string.copy), { copySecret(context, key) }, Modifier.weight(1f))
        }
    }
}

/** Marked as sensitive, so Android does not show it in the clipboard preview. */
private fun copySecret(context: Context, secret: String) {
    val clip = ClipData.newPlainText(context.getString(R.string.recovery_key), secret)
    val sensitive =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
    clip.description.extras = PersistableBundle().apply { putBoolean(sensitive, true) }
    context.getSystemService<ClipboardManager>()?.setPrimaryClip(clip)
}

/** Neither screenshots nor the list of recent apps may keep the key. */
@Composable
private fun HideFromScreenshots() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
