package io.github.danix29.irontier.domain.update

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** @property name what the user sees, for example 0.3.0. */
data class AppVersion(val code: Int, val name: String)

sealed interface UpdateState {
    data object None : UpdateState

    data class Downloading(val version: AppVersion) : UpdateState

    /** @property installsAlone false while Android wants the user to confirm it. */
    data class Ready(val version: AppVersion, val installsAlone: Boolean) : UpdateState
}

enum class CheckResult { UP_TO_DATE, READY, FAILED }

/**
 * Keeps an app that no store updates up to date. It only works while the app is open or being closed: there is nothing
 * scheduled in the background.
 */
interface AppUpdater {
    val installed: AppVersion
    val state: StateFlow<UpdateState>

    /** Whether it looks for new versions and installs them without being asked. */
    val isAutomatic: Flow<Boolean>

    /** False until the user allows this app to install packages, which Android asks for once. */
    val isAllowed: Boolean

    suspend fun setAutomatic(isAutomatic: Boolean)

    /** The app is on the screen: a good moment to look for a new version, unless it was done not long ago. */
    fun onShown()

    /** @param isIdle false when closing the app now would lose something the user was doing. */
    fun onHidden(isIdle: Boolean)

    /** Looks now, because the user asked. */
    suspend fun check(): CheckResult

    /** Installs the version that is ready. The app closes, or Android asks first. */
    fun install()
}
