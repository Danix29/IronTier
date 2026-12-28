package io.github.danix29.irontier.presentation.checkin

import android.database.SQLException
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.checkin.CheckInResult
import io.github.danix29.irontier.domain.checkin.LocationFix
import io.github.danix29.irontier.domain.checkin.LocationOutcome
import io.github.danix29.irontier.domain.checkin.LocationProvider
import io.github.danix29.irontier.domain.checkin.PhotoCompressor
import io.github.danix29.irontier.domain.repository.RoutineRepository
import io.github.danix29.irontier.domain.repository.SettingsRepository
import io.github.danix29.irontier.domain.session.StartWorkout
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.presentation.nav.CheckInDestination
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface CheckInState {
    data object Framing : CheckInState

    data object Working : CheckInState

    /** Ready to start. [distanceMeters] is null when there is no usual gym yet. */
    class Verified(val photo: ByteArray, val fix: LocationFix, val distanceMeters: Double?) : CheckInState

    data class Rejected(val reason: Rejection) : CheckInState

    data object Started : CheckInState
}

sealed interface Rejection {
    data object NoPermission : Rejection
    data object LocationDisabled : Rejection
    data object NoLocation : Rejection
    data object MockLocation : Rejection
    data object StaleLocation : Rejection
    data object LowAccuracy : Rejection
    data object PhotoFailed : Rejection
    data object NotStarted : Rejection
    data class TooFar(val distanceMeters: Double) : Rejection
}

@HiltViewModel
class CheckInViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val location: LocationProvider,
    private val compressor: PhotoCompressor,
    private val startWorkout: StartWorkout,
    private val generatePlan: GenerateWeeklyPlan,
    private val routines: RoutineRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val destination = CheckInDestination.from(savedState)
    private val mutableState = MutableStateFlow<CheckInState>(CheckInState.Framing)
    val state: StateFlow<CheckInState> = mutableState.asStateFlow()

    fun retry() {
        mutableState.value = CheckInState.Framing
    }

    fun onCaptureStarted() {
        mutableState.value = CheckInState.Working
    }

    fun onCaptureFailed() {
        mutableState.value = CheckInState.Rejected(Rejection.PhotoFailed)
    }

    fun onPhoto(jpeg: ByteArray, rotationDegrees: Int) {
        mutableState.value = CheckInState.Working
        viewModelScope.launch {
            // Both at once: the fix can take several seconds.
            val photo = async { runCatching { compressor.compress(jpeg, rotationDegrees) }.getOrNull() }
            val outcome = location.currentFix()
            mutableState.value = photo.await()?.let { review(it, outcome) } ?: CheckInState.Rejected(Rejection.PhotoFailed)
        }
    }

    private suspend fun review(photo: ByteArray, outcome: LocationOutcome): CheckInState = when (outcome) {
        LocationOutcome.PermissionDenied -> CheckInState.Rejected(Rejection.NoPermission)
        LocationOutcome.Disabled -> CheckInState.Rejected(Rejection.LocationDisabled)
        LocationOutcome.Unavailable -> CheckInState.Rejected(Rejection.NoLocation)
        is LocationOutcome.Found -> when (val result = startWorkout.verify(outcome.fix)) {
            is CheckInResult.Accepted -> CheckInState.Verified(photo, outcome.fix, result.distanceMeters)
            else -> CheckInState.Rejected(result.toRejection())
        }
    }

    fun start(saveAsUsualGym: Boolean) {
        val verified = mutableState.value as? CheckInState.Verified ?: return
        mutableState.value = CheckInState.Working
        viewModelScope.launch {
            mutableState.value = try {
                when (val result = startWorkout(workout(), verified.fix, verified.photo, saveAsUsualGym)) {
                    is CheckInResult.Accepted -> CheckInState.Started
                    else -> CheckInState.Rejected(result.toRejection())
                }
            } catch (error: IOException) {
                Log.e(TAG, "check-in could not be saved", error)
                CheckInState.Rejected(Rejection.NotStarted)
            } catch (error: SQLException) {
                Log.e(TAG, "check-in could not be saved", error)
                CheckInState.Rejected(Rejection.NotStarted)
            }
        }
    }

    private suspend fun workout(): Workout {
        val planned = destination.planDay?.let { day ->
            generatePlan(settings.settings.first().equipment)?.days?.getOrNull(day)?.toRoutineExercises()
        }
        val saved = destination.routineId?.let { id -> routines.routines.first().firstOrNull { it.id == id }?.exercises }
        return Workout(destination.title, planned ?: saved.orEmpty())
    }

    private fun CheckInResult.toRejection(): Rejection = when (this) {
        is CheckInResult.TooFar -> Rejection.TooFar(distanceMeters)
        CheckInResult.MockLocation -> Rejection.MockLocation
        CheckInResult.StaleLocation -> Rejection.StaleLocation
        CheckInResult.LowAccuracy -> Rejection.LowAccuracy
        is CheckInResult.Accepted -> error("accepted results are not rejections")
    }

    private companion object {
        const val TAG = "CheckInViewModel"
    }
}
