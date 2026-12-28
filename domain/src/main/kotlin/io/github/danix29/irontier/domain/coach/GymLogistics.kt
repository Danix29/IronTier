package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.gym.TimeVerdict
import io.github.danix29.irontier.domain.gym.TrainingTimeAdvisor
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.Mechanic
import kotlin.math.roundToInt

/** Time, queues and equipment of the real gym. Rules R041-R050, plus R080. */
object GymLogistics {
    private const val MAX_EXERCISES = 8
    private const val MAX_MINUTES = 90
    private const val MIN_SETS = 2
    private const val SUPERSET_REST_SECONDS = 15
    private const val CALM_CONTENTION = 0.4
    private const val CROWDED = 75

    /** R048: another exercise for the same job, or nothing if the gym has none. */
    fun replaceMissing(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        return items.mapNotNull { item ->
            if (context.gym.has(item.traits.station)) return@mapNotNull item
            SubstituteFinder.find(item.exercise, context, taken).firstOrNull()?.let { other ->
                taken += other.id
                item.swap(other, "R048", "Tu gimnasio no tiene lo necesario para ${item.exercise.name}.")
            }
        }
    }

    /** R047: only changes what would really have a queue, and only for something with less. */
    fun avoidQueues(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        if (!context.today.isPeakMode) return items
        val occupancy = context.expectedOccupancy
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        return items.map { item ->
            val wait = TrainingTimeAdvisor.wait(context.gym, item.traits.station, occupancy)
            if (TrainingTimeAdvisor.verdictOf(wait) == TimeVerdict.OPTIMAL) return@map item
            val other = SubstituteFinder.find(item.exercise, context, taken) { _, traits ->
                traits.pattern == item.traits.pattern && JointGuard.allows(item, traits, context) &&
                    TrainingTimeAdvisor.verdictOf(TrainingTimeAdvisor.wait(context.gym, traits.station, occupancy)) == TimeVerdict.OPTIMAL
            }.firstOrNull() ?: return@map item
            taken += other.id
            item.swap(other, "R047", "Menos cola que ${item.exercise.name} en hora punta.")
        }
    }

    /** Seconds under tension of the whole exercise. R027 and R094: one-sided work and long limbs take longer. */
    fun workSeconds(item: CoachItem, context: CoachContext): Int {
        val amount = (item.target.range.first + item.target.range.last) / 2.0
        val perSet = if (item.exercise.loadType == LoadType.DURATION) {
            amount
        } else {
            amount * (item.tempo?.secondsPerRep ?: DEFAULT_REP_SECONDS) * BiometricAdapter.repetitionLength(context)
        }
        return (item.sets * perSet * (if (item.traits.isUnilateral) 2 else 1)).roundToInt()
    }

    /** R049 and R050. */
    fun time(items: List<CoachItem>, warmUpSeconds: Int, context: CoachContext) = SessionTime(
        warmUpSeconds = warmUpSeconds,
        workSeconds = items.sumOf { workSeconds(it, context) },
        restSeconds = items.withIndex().sumOf { (index, item) ->
            // In a superset, the change to the second exercise comes after every set, also after the last one.
            val leadsPair = item.superset != null && items.getOrNull(index + 1)?.superset == item.superset
            (if (leadsPair) item.sets else item.sets - 1) * item.restSeconds
        },
        setupSeconds = items.sumOf { it.traits.station.setupSeconds },
    )

    /** R044: with queues, leaving a station means losing it. */
    fun canPair(first: CoachItem, second: CoachItem, context: CoachContext): Boolean {
        val areAccessories = first.exercise.mechanic == Mechanic.ISOLATION && second.exercise.mechanic == Mechanic.ISOLATION
        val areOpposed = first.exercise.primaryMuscles.none { it in second.exercise.primaryMuscles } &&
            first.traits.pattern != second.traits.pattern && first.sets == second.sets
        if (!areAccessories || !areOpposed || first.superset != null || second.superset != null) return false
        if (context.expectedOccupancy < CROWDED || first.traits.station == second.traits.station) return true
        return listOf(first, second).all { context.gym.contentionOf(it.traits.station) <= CALM_CONTENTION }
    }

    /**
     * Makes the session fit, from the least to the most costly sacrifice.
     *
     * @param minutes what the user has; null only applies the general limit.
     */
    fun fit(items: List<CoachItem>, minutes: Int?, warmUpSeconds: Int, context: CoachContext): List<CoachItem> {
        val limit = minOf(minutes ?: MAX_MINUTES, MAX_MINUTES) * 60
        var fitted = trimToMaximum(items)
        while (time(fitted, warmUpSeconds, context).totalSeconds > limit) {
            fitted = pair(fitted, context) ?: shorten(fitted, Mechanic.ISOLATION) ?: drop(fitted, Mechanic.ISOLATION)
                ?: shorten(fitted, Mechanic.COMPOUND) ?: drop(fitted, Mechanic.COMPOUND) ?: return fitted
        }
        return fitted
    }

    /** R080. */
    private fun trimToMaximum(items: List<CoachItem>): List<CoachItem> {
        var trimmed = items
        while (trimmed.size > MAX_EXERCISES) {
            trimmed = drop(trimmed, Mechanic.ISOLATION) ?: drop(trimmed, Mechanic.COMPOUND) ?: return trimmed
        }
        return trimmed
    }

    /** R043: brings the two exercises together and only rests after the second. */
    private fun pair(items: List<CoachItem>, context: CoachContext): List<CoachItem>? {
        for (first in items) {
            val second = items.firstOrNull { it !== first && canPair(first, it, context) } ?: continue
            val group = (items.mapNotNull { it.superset }.maxOrNull() ?: 0) + 1
            val text = "En superserie: alterna una serie de cada uno."
            return items.filter { it !== second }.flatMap { item ->
                if (item !== first) return@flatMap listOf(item)
                listOf(
                    first.copy(superset = group, restSeconds = SUPERSET_REST_SECONDS).note("R043", text),
                    second.copy(superset = group).note("R043", text),
                )
            }
        }
        return null
    }

    /** R041 and R042: from the last exercise to the first, never under two sets. */
    private fun shorten(items: List<CoachItem>, mechanic: Mechanic): List<CoachItem>? {
        val index = items.indices.filter { items[it].exercise.mechanic == mechanic && items[it].sets > MIN_SETS }
            .maxWithOrNull(compareBy({ items[it].sets }, { it })) ?: return null
        val chosen = items[index]
        return items.map { if (it === chosen || it.superset != null && it.superset == chosen.superset) it.withSets(it.sets - 1) else it }
    }

    private fun drop(items: List<CoachItem>, mechanic: Mechanic): List<CoachItem>? {
        val dropped = items.lastOrNull { it.exercise.mechanic == mechanic }?.takeIf { items.size > 1 } ?: return null
        return items.filter { it !== dropped }.map { item ->
            if (item.superset == null || item.superset != dropped.superset) {
                item
            } else {
                item.copy(superset = null, restSeconds = maxOf(item.restSeconds, dropped.restSeconds), notes = item.notes.filter { it.rule != "R043" })
            }
        }
    }

    private const val DEFAULT_REP_SECONDS = 4
}
