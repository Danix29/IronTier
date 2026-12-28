package io.github.danix29.irontier.presentation.body

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.coach.AdherenceCoach
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.repository.WorkoutRepository
import io.github.danix29.irontier.domain.tier.MuscleTier
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierRank
import io.github.danix29.irontier.domain.tier.TierReport
import io.github.danix29.irontier.domain.usecase.AnatomyMap
import io.github.danix29.irontier.domain.usecase.CelebrateRanks
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.Meter
import io.github.danix29.irontier.presentation.components.ScreenPadding
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.motion.TiltedLight
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import io.github.danix29.irontier.presentation.theme.fatigueColor
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class BodyViewModel @Inject constructor(
    observeAnatomyMap: ObserveAnatomyMap,
    celebrateRanks: CelebrateRanks,
    workouts: WorkoutRepository,
) : ViewModel() {
    private val mutableRises = MutableStateFlow<List<RankUp>>(emptyList())

    /** What has gone up a tier and has not been celebrated yet. */
    val rises: StateFlow<List<RankUp>> = mutableRises.asStateFlow()

    /** Restarts when the screen comes back, which also refreshes the fatigue that faded meanwhile. */
    val map: StateFlow<AnatomyMap?> = flow { emitAll(observeAnatomyMap()) }
        .combine(workouts.activeSession.map { it != null }.distinctUntilChanged()) { map, isTraining ->
            val risen = map?.let { celebrateRanks(it.tiers, isTraining) }.orEmpty()
            if (risen.isNotEmpty()) mutableRises.value = risen
            map
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun celebrated() {
        mutableRises.value = emptyList()
    }
}

enum class BodyMode { TIERS, RECOVERY }

@Composable
fun BodyRoute(viewModel: BodyViewModel = hiltViewModel()) {
    val map by viewModel.map.collectAsStateWithLifecycle()
    val rises by viewModel.rises.collectAsStateWithLifecycle()
    map?.let { BodyScreen(it) } ?: Loading()
    if (rises.isNotEmpty()) RankUpMoment(rises, viewModel::celebrated)
}

@Composable
fun BodyScreen(map: AnatomyMap, modifier: Modifier = Modifier) {
    TiltedLight()
    var mode by rememberSaveable { mutableStateOf(BodyMode.TIERS) }
    var selected by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    val materialOf = { muscle: MuscleGroup ->
        when (mode) {
            BodyMode.TIERS -> map.tiers.muscles.getValue(muscle).rank.tier.material
            BodyMode.RECOVERY -> fatigueColor(map.recovery.getValue(muscle).fatigue).material
        }
    }

    Column(
        modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
    ) {
        GlobalRank(map.tiers, Modifier.padding(horizontal = ScreenPadding).padding(top = 8.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val figureWidth = minOf(maxWidth / 2, maxHeight * (BodyFigure.WIDTH / BodyFigure.HEIGHT))
            Row {
                BodyView.entries.forEach { view ->
                    BodyMap(view, materialOf, selected, { selected = if (it == selected) null else it }, Modifier.width(figureWidth))
                }
            }
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 104.dp).padding(horizontal = ScreenPadding),
            contentAlignment = Alignment.CenterStart,
        ) {
            val muscle = selected
            when {
                muscle == null -> Legend(mode)
                mode == BodyMode.TIERS -> MuscleRankDetail(muscle, map.tiers.muscles.getValue(muscle))
                else -> MuscleRecoveryDetail(muscle, map.recovery.getValue(muscle))
            }
        }
        Segmented(
            BodyMode.entries,
            mode,
            label = { stringResource(if (it == BodyMode.TIERS) R.string.mode_tiers else R.string.mode_recovery) },
            onSelect = { mode = it },
            modifier = Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp),
        )
    }
}

@Composable
private fun GlobalRank(tiers: TierReport, modifier: Modifier = Modifier) {
    val rank = tiers.global
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(rank.tier.label),
            style = MaterialTheme.typography.displaySmall,
            color = if (rank.tier == Tier.UNRANKED) IronColors.Chalk else rank.tier.color,
        )
        Hint(rankProgress(rank))
        AdherenceCoach.closestPromotion(tiers)?.let { muscle ->
            Hint(stringResource(R.string.closest_promotion, stringResource(muscle.label), rankProgress(tiers.muscles.getValue(muscle).rank)))
        }
    }
}

@Composable
private fun rankProgress(rank: TierRank): String {
    val next = Tier.entries.getOrNull(rank.tier.ordinal + 1)
    return when {
        rank.tier == Tier.UNRANKED -> stringResource(R.string.rank_missing)
        next == null -> stringResource(R.string.rank_highest)
        else -> stringResource(R.string.rank_progress, (rank.progressToNext * 100).toInt(), stringResource(next.label))
    }
}

@Composable
private fun MuscleRankDetail(muscle: MuscleGroup, state: MuscleTier) {
    val tier = state.rank.tier
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(stringResource(muscle.label), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(tier.label),
                style = MaterialTheme.typography.titleLarge,
                color = if (tier == Tier.UNRANKED) IronColors.ChalkMuted else tier.color,
            )
        }
        if (tier != Tier.UNRANKED) Meter(state.rank.progressToNext.toFloat(), color = tier.color)
        Hint(
            if (tier == Tier.UNRANKED) {
                stringResource(R.string.muscle_unranked)
            } else {
                stringResource(
                    R.string.muscle_volume,
                    formatDecimal((state.weeklySets * 10).roundToInt() / 10.0),
                    (state.consistency * 8).roundToInt(),
                )
            },
        )
    }
}

@Composable
private fun MuscleRecoveryDetail(muscle: MuscleGroup, state: MuscleRecovery) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(stringResource(muscle.label), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(state.status.label),
                style = MaterialTheme.typography.titleLarge,
                color = fatigueColor(state.fatigue),
            )
        }
        Meter(1 - state.fatigue.toFloat(), color = fatigueColor(state.fatigue))
        val hours = ceil(state.hoursUntilRecovered).toInt()
        Hint(
            when {
                state.lastStimulusAt == null -> stringResource(R.string.recovery_never)
                hours == 0 -> stringResource(R.string.recovery_ready)
                else -> pluralStringResource(R.plurals.recovery_hours, hours, hours)
            },
        )
    }
}

@Composable
private fun Legend(mode: BodyMode) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (mode) {
            BodyMode.TIERS -> {
                val tiers = Tier.entries - Tier.UNRANKED
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    tiers.forEach { TierGem(it, Modifier.size(28.dp)) }
                }
                LegendEnds(stringResource(tiers.first().label), stringResource(tiers.last().label))
            }
            BodyMode.RECOVERY -> {
                val scale = List(5) { fatigueColor(it / 4.0) }
                Box(Modifier.fillMaxWidth().height(8.dp).background(Brush.horizontalGradient(scale), CircleShape))
                LegendEnds(stringResource(R.string.recovery_recovered), stringResource(R.string.recovery_fatigued))
            }
        }
        Hint(stringResource(R.string.body_hint))
    }
}

@Composable
private fun LegendEnds(start: String, end: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(start, end).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = IronColors.ChalkMuted) }
    }
}
