package io.github.danix29.irontier.presentation.update

import android.util.Log
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.update.AppUpdater
import io.github.danix29.irontier.domain.update.AppVersion
import io.github.danix29.irontier.domain.update.CheckResult
import io.github.danix29.irontier.domain.update.UpdateState
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class UpdateViewModel @Inject constructor(private val updater: AppUpdater, private val rooms: LiveRooms) : ViewModel() {
    val installed: AppVersion = updater.installed
    val state: StateFlow<UpdateState> = updater.state
    val isAutomatic: StateFlow<Boolean> = updater.isAutomatic.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val isAllowed: Boolean get() = updater.isAllowed

    private val mutableIsChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = mutableIsChecking.asStateFlow()

    private val mutableAnswer = MutableStateFlow<Int?>(null)

    /** Text for the last check the user asked for. Null when there is something better to show. */
    val answer: StateFlow<Int?> = mutableAnswer.asStateFlow()

    fun onShown() = updater.onShown()

    /** @param isIdle whether the screen can be lost without losing work. */
    fun onHidden(isIdle: Boolean) = updater.onHidden(isIdle && rooms.state.value is RoomState.Closed)

    fun install() = updater.install()

    fun setAutomatic(isAutomatic: Boolean) {
        viewModelScope.launch {
            try {
                updater.setAutomatic(isAutomatic)
            } catch (error: IOException) {
                Log.w("UpdateViewModel", "the setting could not be saved", error)
            }
        }
    }

    fun check() {
        if (!mutableIsChecking.compareAndSet(expect = false, update = true)) return
        mutableAnswer.value = null
        viewModelScope.launch {
            try {
                mutableAnswer.value = textOf(updater.check())
            } finally {
                mutableIsChecking.value = false
            }
        }
    }

    @StringRes
    private fun textOf(result: CheckResult): Int? = when (result) {
        CheckResult.UP_TO_DATE -> R.string.update_none
        CheckResult.FAILED -> R.string.update_failed
        CheckResult.READY -> null
    }
}
