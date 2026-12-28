package io.github.danix29.irontier.presentation.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.repository.ExerciseRepository
import io.github.danix29.irontier.domain.social.LiveMember
import io.github.danix29.irontier.domain.social.LiveRooms
import io.github.danix29.irontier.domain.social.LiveSet
import io.github.danix29.irontier.domain.social.RoomCode
import io.github.danix29.irontier.domain.social.RoomEnd
import io.github.danix29.irontier.domain.social.RoomState
import io.github.danix29.irontier.domain.social.SocialAccountRepository
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.setText
import io.github.danix29.irontier.presentation.theme.IronColors
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class RoomViewModel @Inject constructor(
    private val rooms: LiveRooms,
    accounts: SocialAccountRepository,
    exercises: ExerciseRepository,
) : SocialViewModel() {
    val state: StateFlow<RoomState> = rooms.state
    val ownId: StateFlow<String?> =
        accounts.account.map { it?.id }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val catalog: StateFlow<Map<String, Exercise>> = exercises.exercises.map { all -> all.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun create() = attempt { rooms.create() }
    fun join(code: RoomCode) = attempt { rooms.join(code) }
    fun reconnect() = rooms.reconnect()
    fun leave() = rooms.leave()
}

@Composable
fun RoomRoute(onBack: () -> Unit, viewModel: RoomViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val ownId by viewModel.ownId.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    var isScanning by rememberSaveable { mutableStateOf(false) }
    if (isScanning) {
        QrScanner(
            stringResource(R.string.scan_room),
            RoomCode::parse,
            onRead = {
                isScanning = false
                viewModel.join(it)
            },
            onBack = { isScanning = false },
        )
        return
    }
    WithMessages(viewModel.messages) {
        when (val current = state) {
            is RoomState.Closed -> RoomDoor(current.end, isBusy, viewModel::create, viewModel::join, { isScanning = true }, onBack)
            is RoomState.Open -> OpenRoom(current, ownId, catalog, viewModel::reconnect, viewModel::leave, onBack)
        }
    }
}

@Composable
fun RoomDoor(
    end: RoomEnd?,
    isBusy: Boolean,
    onCreate: () -> Unit,
    onJoin: (RoomCode) -> Unit,
    onScan: () -> Unit,
    onBack: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val code = RoomCode.parse(typed)
    IronScreen(
        Modifier.imePadding(),
        title = stringResource(R.string.live_room),
        onBack = onBack,
        actions = {
            CodeField(typed, stringResource(R.string.room_code), hint = null) { typed = it }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuietButton(stringResource(R.string.scan_qr), onScan, Modifier.weight(1f), enabled = !isBusy)
                QuietButton(
                    stringResource(R.string.room_join),
                    { code?.let(onJoin) },
                    Modifier.weight(1f),
                    enabled = !isBusy && code != null,
                )
            }
            MainButton(stringResource(R.string.room_create), onCreate, enabled = !isBusy)
        },
    ) {
        if (end != null) item { Text(stringResource(end.label), style = MaterialTheme.typography.titleMedium) }
        item { Text(stringResource(R.string.room_text), style = MaterialTheme.typography.bodyLarge) }
    }
}

private val RoomEnd.label: Int
    get() = when (this) {
        RoomEnd.EXPIRED -> R.string.room_ended_expired
        RoomEnd.REPLACED -> R.string.room_ended_replaced
        RoomEnd.LOST -> R.string.room_ended_lost
    }

@Composable
fun OpenRoom(
    state: RoomState.Open,
    ownId: String?,
    catalog: Map<String, Exercise>,
    onReconnect: () -> Unit,
    onLeave: () -> Unit,
    onBack: () -> Unit,
) {
    IronScreen(
        title = stringResource(R.string.live_room),
        onBack = onBack,
        actions = {
            if (!state.isConnected) {
                Hint(stringResource(R.string.room_lost), color = IronColors.Recovering)
                MainButton(stringResource(R.string.room_retry), onReconnect)
            }
            QuietButton(stringResource(R.string.room_leave), onLeave, Modifier.fillMaxWidth(), color = IronColors.Error)
        },
    ) {
        item {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                QrImage(state.code.link, stringResource(R.string.room_qr), Modifier.widthIn(max = 180.dp))
                Text(state.code.value, style = MaterialTheme.typography.displayMedium)
            }
        }
        item { SectionTitle(stringResource(R.string.room_people)) }
        items(state.room.members, key = { it.id }) { MemberPanel(it, it.id == ownId, catalog) }
    }
}

@Composable
private fun MemberPanel(member: LiveMember, isOwn: Boolean, catalog: Map<String, Exercise>) {
    Panel {
        Text(if (isOwn) stringResource(R.string.you) else member.name, style = MaterialTheme.typography.titleMedium)
        val set = member.lastSet
        if (set == null) {
            Hint(stringResource(R.string.room_no_sets))
        } else {
            val exercise = catalog[set.exerciseId]
            Text(liveSetText(set, exercise), style = MaterialTheme.typography.headlineSmall)
            Hint(
                stringResource(
                    R.string.room_last_set,
                    exercise?.name ?: stringResource(R.string.room_unknown_exercise),
                    stringResource(R.string.rir_value, set.rir),
                ),
            )
        }
    }
}

@Composable
fun liveSetText(set: LiveSet, exercise: Exercise?): String =
    if (exercise?.loadType == LoadType.DURATION) setText(set.weightKg, 0, set.amount) else setText(set.weightKg, set.amount, 0)
