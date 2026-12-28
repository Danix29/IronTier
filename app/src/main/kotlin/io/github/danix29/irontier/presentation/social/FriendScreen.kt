package io.github.danix29.irontier.presentation.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.social.CircleRepository
import io.github.danix29.irontier.domain.social.Friend
import io.github.danix29.irontier.domain.social.MuscleDuel
import io.github.danix29.irontier.domain.social.Standing
import io.github.danix29.irontier.domain.social.Versus
import io.github.danix29.irontier.presentation.body.BodyFigure
import io.github.danix29.irontier.presentation.body.BodyMap
import io.github.danix29.irontier.presentation.body.BodyView
import io.github.danix29.irontier.presentation.body.material
import io.github.danix29.irontier.presentation.components.ConfirmDialog
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.ScreenHeader
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.components.points
import io.github.danix29.irontier.presentation.motion.TiltedLight
import io.github.danix29.irontier.presentation.nav.FriendDestination
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

sealed interface FriendState {
    data object Loading : FriendState

    /** Not a friend any more. */
    data object Gone : FriendState

    /** @property versus null while the friend shares nothing. */
    data class Ready(val friend: Friend, val versus: Versus?) : FriendState
}

@HiltViewModel
class FriendViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: CircleRepository,
) : SocialViewModel() {
    private val id = FriendDestination.from(savedState).friendId

    val state: StateFlow<FriendState> = combine(repository.circle, repository.snapshot) { circle, mine ->
        val friend = circle.friends.firstOrNull { it.id == id } ?: return@combine FriendState.Gone
        val theirs = friend.snapshot
        // Both sides are compared as they are published, so both people see the same result.
        val versus = if (mine == null || theirs == null) null else Versus.between(mine.muscleScores, theirs.muscleScores)
        FriendState.Ready(friend, versus)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FriendState.Loading)

    fun remove() = attempt { repository.remove(id) }
}

@Composable
fun FriendRoute(onBack: () -> Unit, viewModel: FriendViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var isRemoving by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state) { if (state == FriendState.Gone) onBack() }
    val current = state as? FriendState.Ready ?: return Loading()
    WithMessages(viewModel.messages) { FriendScreen(current, onBack, { isRemoving = true }) }
    if (isRemoving) {
        ConfirmDialog(
            title = stringResource(R.string.friend_remove_title, current.friend.name),
            text = stringResource(R.string.friend_remove_text),
            confirm = stringResource(R.string.friend_remove),
            onConfirm = viewModel::remove,
            onDismiss = { isRemoving = false },
            isDestructive = true,
        )
    }
}

enum class VersusMode { DUEL, COMPARE }

@Composable
fun FriendScreen(state: FriendState.Ready, onBack: () -> Unit, onRemove: () -> Unit) {
    val friend = state.friend
    val header: @Composable () -> Unit = {
        TextButton(onRemove) { Text(stringResource(R.string.remove), color = IronColors.ChalkMuted) }
    }
    val versus = state.versus
    if (versus == null) {
        IronScreen(title = friend.name, onBack = onBack, headerAction = header) {
            item { Hint(stringResource(R.string.friend_no_data, friend.name)) }
        }
        return
    }
    var mode by rememberSaveable { mutableStateOf(VersusMode.DUEL) }
    var selected by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    val slider = rememberSliderState(0.5f)
    val split = remember(slider) { { slider.value } }
    val select = { muscle: MuscleGroup? -> selected = if (muscle == selected) null else muscle }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        ScreenHeader(friend.name, onBack, header)
        Column(Modifier.padding(horizontal = ScreenPadding)) {
            friend.snapshot?.let { snapshot ->
                StreakText(snapshot.streak)
                snapshot.bodyWeightKg?.let { Hint(stringResource(R.string.friend_weight, formatDecimal(it))) }
            }
        }
        TiltedLight()
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val figure = Modifier.width(minOf(maxWidth / 2, maxHeight * (BodyFigure.WIDTH / BodyFigure.HEIGHT)))
            Row {
                BodyView.entries.forEach { view ->
                    when (mode) {
                        VersusMode.DUEL -> BodyMap(view, { versus.duels.getValue(it).standing.color.material }, selected, select, figure)
                        VersusMode.COMPARE -> SplitBodyMap(view, versus, split, selected, select, figure)
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(horizontal = ScreenPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            val muscle = selected
            if (muscle == null) VersusSummary(versus) else DuelDetail(versus.duels.getValue(muscle), friend.name)
        }
        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp)) {
            if (mode == VersusMode.COMPARE) SplitSlider(slider, friend.name)
            Segmented(
                VersusMode.entries,
                mode,
                { stringResource(if (it == VersusMode.DUEL) R.string.versus_duel else R.string.versus_compare) },
                { mode = it },
            )
        }
    }
}

/**
 * The user's tiers on the left of the line and the friend's on the right, over the same figure.
 *
 * @param split read only while drawing: moving the slider repaints, but composes and measures nothing.
 */
@Composable
private fun SplitBodyMap(
    view: BodyView,
    versus: Versus,
    split: () -> Float,
    selected: MuscleGroup?,
    onSelect: (MuscleGroup?) -> Unit,
    modifier: Modifier,
) {
    Box {
        BodyMap(view, { versus.duels.getValue(it).mine.tier.material }, selected, onSelect, modifier)
        BodyMap(
            view,
            { versus.duels.getValue(it).theirs.tier.material },
            selected,
            onSelect,
            modifier.clearAndSetSemantics {}.drawWithContent {
                val x = size.width * split()
                clipRect(left = x) {
                    drawRect(IronColors.Black)
                    this@drawWithContent.drawContent()
                }
                drawLine(IronColors.Chalk, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5.dp.toPx())
            },
        )
    }
}

@Composable
private fun SplitSlider(slider: SliderState, name: String) {
    val description = stringResource(R.string.versus_slider)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Hint(stringResource(R.string.you))
        Hint(name)
    }
    Slider(
        slider,
        { slider.value = it },
        Modifier.semantics { contentDescription = description },
        colors = SliderDefaults.colors(
            thumbColor = IronColors.Chalk,
            activeTrackColor = IronColors.ChalkMuted,
            inactiveTrackColor = IronColors.Edge,
        ),
    )
}

@Composable
private fun VersusSummary(versus: Versus) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.versus_score, versus.wins, versus.losses), style = MaterialTheme.typography.headlineSmall)
        val closest = versus.conquests.take(CLOSEST_SHOWN).map {
            val points = points(it.gap).coerceAtLeast(1)
            pluralStringResource(R.plurals.versus_closest_item, points, stringResource(it.muscle.label), points)
        }
        Hint(
            if (closest.isEmpty()) {
                stringResource(R.string.versus_all_yours)
            } else {
                stringResource(R.string.versus_closest, closest.joinToString())
            },
        )
        Hint(stringResource(R.string.body_hint))
    }
}

@Composable
private fun DuelDetail(duel: MuscleDuel, name: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(stringResource(duel.muscle.label), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(duel.standing.label),
                style = MaterialTheme.typography.titleLarge,
                color = if (duel.standing == Standing.UNKNOWN) IronColors.ChalkMuted else duel.standing.color,
            )
        }
        Hint(
            stringResource(
                R.string.versus_muscle,
                stringResource(duel.mine.tier.label).lowercase(),
                name,
                stringResource(duel.theirs.tier.label).lowercase(),
            ),
        )
    }
}

private val Standing.label: Int
    get() = when (this) {
        Standing.AHEAD -> R.string.versus_ahead
        Standing.TIED -> R.string.versus_tied
        Standing.WITHIN_REACH -> R.string.versus_within_reach
        Standing.BEHIND -> R.string.versus_behind
        Standing.UNKNOWN -> R.string.versus_unknown
    }

private const val CLOSEST_SHOWN = 3
