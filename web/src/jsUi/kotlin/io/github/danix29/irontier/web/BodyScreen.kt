package io.github.danix29.irontier.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.coach.AdherenceCoach
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.tier.MuscleTier
import io.github.danix29.irontier.domain.tier.RankUp
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierRank
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.theme.IronColors
import io.github.danix29.irontier.presentation.theme.color
import io.github.danix29.irontier.presentation.theme.fatigueColor
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal fun Ui.bodyScreen(graph: Graph) = scope("body") {
    val map = remember(graph) { graph.observeMap() }.observed(null)
    var isRecovery by keptState("recovery", false)
    var selected by state<MuscleGroup?>(null)
    var rises by state(emptyList<RankUp>())
    effect(map) {
        val isTraining = graph.store.data.value.sessions.any { it.endedAt == null }
        if (map != null) uiScope.launch { graph.celebrateRanks(map.tiers, isTraining).takeIf { it.isNotEmpty() }?.let { rises = it } }
        null
    }
    if (map == null) return@scope loading()

    val materials = MuscleGroup.entries.associateWith { muscle ->
        if (isRecovery) fatigueColor(map.recovery.getValue(muscle).fatigue).material() else tierMaterials.getValue(map.tiers.muscles.getValue(muscle).rank.tier)
    }
    el("section", "page map") {
        column("rank") {
            val rank = map.tiers.global
            el("h1", "display", "style" to "color:${(if (rank.tier == Tier.UNRANKED) IronColors.Chalk else rank.tier.color).css}") { +t(rank.tier.label) }
            hint(progressOf(rank))
            AdherenceCoach.closestPromotion(map.tiers)?.let { muscle ->
                hint(t(R.string.closest_promotion, t(muscle.label), progressOf(map.tiers.muscles.getValue(muscle).rank)))
            }
        }
        el("div", "figures") {
            BodyView.entries.forEach { view -> bodyMap(view, materials, selected) { selected = if (it == selected) null else it } }
        }
        el("div", "detail", "aria-live" to "polite") {
            val muscle = selected
            when {
                muscle == null -> legend(isRecovery)
                isRecovery -> recoveryDetail(muscle, map.recovery.getValue(muscle))
                else -> rankDetail(muscle, map.tiers.muscles.getValue(muscle))
            }
        }
        segmented(listOf(false, true), isRecovery, { t(if (it) R.string.mode_recovery else R.string.mode_tiers) }) { isRecovery = it }
    }
    if (rises.isNotEmpty()) rankUpMoment(rises) { rises = emptyList() }
}

private fun progressOf(rank: TierRank): String {
    val next = Tier.entries.getOrNull(rank.tier.ordinal + 1)
    return when {
        rank.tier == Tier.UNRANKED -> t(R.string.rank_missing)
        next == null -> t(R.string.rank_highest)
        else -> t(R.string.rank_progress, (rank.progressToNext * 100).toInt(), t(next.label))
    }
}

private fun Ui.detailTitle(name: String, value: String, color: Color) = row("baseline") {
    text(name, "headline grow", "h2")
    el("p", "figure-text", "style" to "color:${color.css}") { +value }
}

private fun Ui.rankDetail(muscle: MuscleGroup, state: MuscleTier) {
    val tier = state.rank.tier
    detailTitle(t(muscle.label), t(tier.label), if (tier == Tier.UNRANKED) IronColors.ChalkMuted else tier.color)
    if (tier == Tier.UNRANKED) return hint(t(R.string.muscle_unranked))
    meter(state.rank.progressToNext, tier.color)
    hint(t(R.string.muscle_volume, formatDecimal((state.weeklySets * 10).roundToInt() / 10.0), (state.consistency * 8).roundToInt()))
}

private fun Ui.recoveryDetail(muscle: MuscleGroup, state: MuscleRecovery) {
    val color = fatigueColor(state.fatigue)
    detailTitle(t(muscle.label), t(state.status.label), color)
    meter(1 - state.fatigue, color)
    val hours = ceil(state.hoursUntilRecovered).toInt()
    hint(
        when {
            state.lastStimulusAt == null -> t(R.string.recovery_never)
            hours == 0 -> t(R.string.recovery_ready)
            else -> pluralStringResource(R.plurals.recovery_hours, hours, hours)
        },
    )
}

private fun Ui.legend(isRecovery: Boolean) {
    val tiers = Tier.entries - Tier.UNRANKED
    if (isRecovery) {
        val scale = List(5) { fatigueColor(it / 4.0).css }.joinToString()
        el("div", "scale", "style" to "background:linear-gradient(90deg,$scale)")
    } else {
        row("between") { tiers.forEach { tierGem(it) } }
    }
    row("between small") {
        text(if (isRecovery) t(R.string.recovery_recovered) else t(tiers.first().label), tag = "span")
        text(if (isRecovery) t(R.string.recovery_fatigued) else t(tiers.last().label), tag = "span")
    }
    hint(t(R.string.body_hint))
}
