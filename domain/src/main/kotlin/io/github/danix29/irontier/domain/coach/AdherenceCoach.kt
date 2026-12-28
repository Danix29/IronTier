package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.tier.Tier
import io.github.danix29.irontier.domain.tier.TierReport
import java.time.Duration
import java.time.Instant

/** Makes it easier to come back tomorrow. Rules R071-R080. */
object AdherenceCoach {
    private val LONG_ABSENCE: Duration = Duration.ofDays(5)
    private const val MINIMUM_EXERCISES = 3
    private const val MINIMUM_SETS = 3
    private const val STUCK_SESSIONS = 4
    private const val SIMILAR_FATIGUE = 0.15
    private const val NEVER_TRAINED_DAYS = 30.0

    /** R071. */
    fun suggestsMinimum(context: CoachContext): Boolean {
        val last = context.trainingDates.lastOrNull()
        return context.today.readiness == Readiness.LOW || last != null && Duration.between(last, context.now) >= LONG_ABSENCE
    }

    /** Three compounds. Without any, the first exercises. */
    fun minimum(items: List<CoachItem>): List<CoachItem> =
        items.filter { it.exercise.mechanic == Mechanic.COMPOUND }.ifEmpty { items }
            .take(MINIMUM_EXERCISES)
            .map { it.withSets(minOf(it.sets, MINIMUM_SETS)) }

    /** R072 and R073: the same exercises during a block, other accessories in the next one. */
    fun stabilize(items: List<CoachItem>, phase: BlockPhase, context: CoachContext): List<CoachItem> {
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        val since = context.now - Duration.ofDays(phase.week * 7L)
        val practised = context.sessions
            .mapValues { (_, sessions) -> sessions.count { session -> session.maxOf { it.completedAt } >= since } }
            .filterValues { it > 0 }
        return items.map { item ->
            val isAccessory = item.exercise.mechanic == Mechanic.ISOLATION
            val other = when {
                item.exercise.id in practised -> null
                isAccessory && phase.block % 2 == 1 ->
                    SubstituteFinder.find(item.exercise, context, taken) { _, traits -> traits.pattern == item.traits.pattern }.firstOrNull()
                else -> SubstituteFinder.find(item.exercise, context, taken) { candidate, traits ->
                    traits.pattern == item.traits.pattern && candidate.id in practised
                }.maxByOrNull { practised.getValue(it.id) }
            } ?: return@map item
            taken += other.id
            item.copy(exercise = other)
        }
    }

    /** R074 and R076. */
    fun encourage(item: CoachItem, context: CoachContext): CoachItem {
        val last = context.sessionsOf(item.exercise).lastOrNull() ?: return item
        var result = item
        val maxes = Autoregulator.maxesBySession(item.exercise, context)
        val before = maxes.dropLast(STUCK_SESSIONS).maxOrNull()
        if (before != null && maxes.takeLast(STUCK_SESSIONS).max() <= before) {
            val other = SubstituteFinder.find(item.exercise, context).firstOrNull()?.let { " Prueba unas semanas con ${it.name}." }
            result = result.note("R074", "Cuatro sesiones sin mejorar.${other.orEmpty()}")
        }
        val kg = last.maxOf { it.weightKg }
        val top = last.filter { it.weightKg == kg }.minOf { if (item.exercise.loadType == LoadType.DURATION) it.durationSeconds else it.reps }
        if (top == 0) return result
        val done = if (kg > 0) "${formatKg(kg)} kg × $top" else "$top"
        val load = item.loadKg?.takeIf { it > 0 && it != kg }?.let { "${formatKg(it)} kg × " }.orEmpty()
        val unit = if (item.exercise.loadType == LoadType.DURATION) " s" else ""
        return result.note("R076", "Última vez, $done$unit. Hoy, $load${maxOf(item.targetAmount, if (load.isEmpty()) top + 1 else 1)}$unit.")
    }

    /** R075. Null while nothing is ranked. */
    fun closestPromotion(tiers: TierReport): MuscleGroup? = tiers.muscles
        .filterValues { it.rank.tier != Tier.UNRANKED && it.rank.tier != Tier.LEGEND }
        .maxByOrNull { it.value.rank.progressToNext }?.key

    /**
     * R078: index of the day to train, among those with the freshest muscles the one left behind for longest.
     *
     * @param days main muscles of each day.
     */
    fun nextDay(days: List<Set<MuscleGroup>>, recovery: Map<MuscleGroup, MuscleRecovery>, now: Instant): Int? {
        val candidates = days.indices.filter { days[it].isNotEmpty() }
        val fatigue = candidates.associateWith { index -> days[index].map { recovery[it]?.fatigue ?: 0.0 }.average() }
        val freshest = fatigue.values.minOrNull() ?: return null
        return candidates.filter { fatigue.getValue(it) <= freshest + SIMILAR_FATIGUE }.maxByOrNull { index ->
            days[index].map { muscle ->
                recovery[muscle]?.lastStimulusAt?.let { Duration.between(it, now).toHours() / 24.0 } ?: NEVER_TRAINED_DAYS
            }.average()
        }
    }

}
