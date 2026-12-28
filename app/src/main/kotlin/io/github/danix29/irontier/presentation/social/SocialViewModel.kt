package io.github.danix29.irontier.presentation.social

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.danix29.irontier.domain.social.SocialException
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Common part of the screens that talk to the server: one action at a time and every failure explained. */
abstract class SocialViewModel : ViewModel() {
    private val mutableIsBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = mutableIsBusy.asStateFlow()

    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** Texts to show once. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    protected fun say(@StringRes message: Int) {
        messageChannel.trySend(message)
    }

    /** Ignores taps that arrive while the previous action is still running. */
    protected fun attempt(@StringRes success: Int? = null, action: suspend () -> Unit) {
        if (!mutableIsBusy.compareAndSet(expect = false, update = true)) return
        launchExplained {
            try {
                action()
                success?.let(::say)
            } finally {
                mutableIsBusy.value = false
            }
        }
    }

    /** For what must not be ignored even if something else is running. */
    protected fun launchExplained(action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
            } catch (error: SocialException) {
                say(error.error.label)
            }
        }
    }
}

/** Shows [messages] over the content, away from the buttons at the bottom. */
@Composable
fun WithMessages(messages: Flow<Int>, content: @Composable () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(messages) { messages.collect { snackbar.showSnackbar(resources.getString(it)) } }
    Box {
        content()
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
            Snackbar(it, containerColor = IronColors.Chalk, contentColor = IronColors.Black, shape = ButtonShape)
        }
    }
}
