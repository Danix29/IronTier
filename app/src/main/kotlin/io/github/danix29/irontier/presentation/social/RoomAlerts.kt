package io.github.danix29.irontier.presentation.social

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.social.LiveEvent
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RoomSignals
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Duration
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch

/** Something a partner has just done that is worth a glance. */
sealed interface RoomAlert {
    data class Rest(val name: String, val duration: Duration) : RoomAlert

    /** @property exercise null when it is one of the partner's own. */
    data class Record(val name: String, val set: LiveSet, val exercise: Exercise?) : RoomAlert
}

@HiltViewModel
class RoomAlertsViewModel @Inject constructor(
    private val rooms: LiveRooms,
    private val exercises: ExerciseRepository,
    private val signals: RoomSignals,
) : ViewModel() {
    private val mutableAlert = MutableStateFlow<RoomAlert?>(null)
    val alert: StateFlow<RoomAlert?> = mutableAlert.asStateFlow()
    val room: StateFlow<RoomState> = rooms.state

    init {
        val alerts = rooms.events.mapNotNull(::alertOf)
        viewModelScope.launch {
            alerts.collectLatest { alert ->
                mutableAlert.value = alert
                when (alert) {
                    is RoomAlert.Rest -> signals.partnerRests()
                    is RoomAlert.Record -> signals.partnerRecord()
                }
                delay(VISIBLE)
                mutableAlert.value = null
            }
        }
        // Leaving the room also silences what was on screen.
        viewModelScope.launch { rooms.state.filter { it is RoomState.Closed }.collect { mutableAlert.value = null } }
    }

    fun reconnect() = rooms.reconnect()

    private suspend fun alertOf(event: LiveEvent): RoomAlert? = when (event) {
        is LiveEvent.Rest -> nameOf(event.userId)?.let { RoomAlert.Rest(it, Duration.ofSeconds(event.seconds.toLong())) }
        is LiveEvent.SetDone -> if (!event.set.isRecord) {
            null
        } else {
            nameOf(event.userId)?.let { name ->
                RoomAlert.Record(name, event.set, exercises.exercises.first().firstOrNull { it.id == event.set.exerciseId })
            }
        }
        is LiveEvent.Present, is LiveEvent.Joined, is LiveEvent.Left -> null
    }

    private fun nameOf(userId: String): String? =
        (rooms.state.value as? RoomState.Open)?.room?.members?.firstOrNull { it.id == userId }?.name

    private companion object {
        val VISIBLE = 4.seconds
    }
}

/** A line over any screen while something happens in the room. It never takes touches. */
@Composable
fun RoomAlerts(modifier: Modifier = Modifier, viewModel: RoomAlertsViewModel = hiltViewModel()) {
    val alert by viewModel.alert.collectAsStateWithLifecycle()
    LifecycleStartEffect(viewModel) {
        viewModel.reconnect() // Android may have cut the connection while the app was not visible.
        onStopOrDispose {}
    }
    // Keeps the text while it fades out.
    var last by remember { mutableStateOf<RoomAlert?>(null) }
    alert?.let { last = it }
    AnimatedVisibility(alert != null, modifier, enter = fadeIn(), exit = fadeOut()) { last?.let { RoomAlertBanner(it) } }
}

@Composable
fun RoomAlertBanner(alert: RoomAlert) {
    Column(
        Modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .fillMaxWidth()
            .padding(horizontal = ScreenPadding, vertical = 8.dp)
            .clip(ButtonShape)
            .background(IronColors.Black)
            .border(1.dp, if (alert is RoomAlert.Record) IronColors.Ahead else IronColors.Edge, ButtonShape)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        when (alert) {
            is RoomAlert.Rest -> Text(
                stringResource(R.string.alert_rest, alert.name, formatCountdown(alert.duration)),
                style = MaterialTheme.typography.titleSmall,
            )
            is RoomAlert.Record -> {
                Text(stringResource(R.string.alert_record, alert.name), style = MaterialTheme.typography.titleSmall, color = IronColors.Ahead)
                val exercise = alert.exercise?.name ?: stringResource(R.string.room_unknown_exercise)
                Hint(stringResource(R.string.room_last_set, exercise, liveSetText(alert.set, alert.exercise)))
            }
        }
    }
}
