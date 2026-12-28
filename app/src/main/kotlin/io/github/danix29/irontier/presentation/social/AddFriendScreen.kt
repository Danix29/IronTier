package io.github.danix29.irontier.presentation.social

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.FriendCode
import io.github.danix29.irontier.domain.social.SocialAccount
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.QuietButton
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class AddFriendViewModel @Inject constructor(
    accounts: SocialAccountRepository,
    private val repository: CircleRepository,
) : SocialViewModel() {
    val account: StateFlow<SocialAccount?> =
        accounts.account.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun invite(code: FriendCode) = attempt(R.string.request_sent) { repository.invite(code) }
}

@Composable
fun AddFriendRoute(onBack: () -> Unit, viewModel: AddFriendViewModel = hiltViewModel()) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    var isScanning by rememberSaveable { mutableStateOf(false) }
    val code = account?.code ?: return Loading()
    if (isScanning) {
        QrScanner(
            stringResource(R.string.scan_friend),
            FriendCode::parse,
            onRead = {
                isScanning = false
                viewModel.invite(it)
            },
            onBack = { isScanning = false },
        )
        return
    }
    WithMessages(viewModel.messages) { AddFriendScreen(code, isBusy, viewModel::invite, { isScanning = true }, onBack) }
}

@Composable
fun AddFriendScreen(own: FriendCode, isBusy: Boolean, onInvite: (FriendCode) -> Unit, onScan: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var typed by rememberSaveable { mutableStateOf("") }
    val code = FriendCode.parse(typed)
    val shared = stringResource(R.string.share_code_text, own.value)
    IronScreen(
        Modifier.imePadding(),
        title = stringResource(R.string.add_friend),
        onBack = onBack,
        actions = {
            CodeField(typed, stringResource(R.string.friend_code), stringResource(R.string.friend_code_hint)) { typed = it }
            QuietButton(stringResource(R.string.scan_qr), onScan, Modifier.fillMaxWidth(), enabled = !isBusy)
            MainButton(stringResource(R.string.send_request), { code?.let(onInvite) }, enabled = !isBusy && code != null)
        },
    ) {
        item {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Text(stringResource(R.string.your_code), style = MaterialTheme.typography.titleMedium)
                QrImage(own.link, stringResource(R.string.your_qr), Modifier.widthIn(max = 220.dp))
                Text(own.value, style = MaterialTheme.typography.displaySmall)
                Row { QuietButton(stringResource(R.string.share_code), { shareText(context, shared) }) }
            }
        }
    }
}

@Composable
fun CodeField(value: String, label: String, hint: String?, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.take(MAX_CODE_INPUT)) },
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = hint?.let { { Text(it) } },
        singleLine = true,
        shape = ButtonShape,
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
    )
}

internal fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}

/** Room for a pasted link. */
private const val MAX_CODE_INPUT = 40
