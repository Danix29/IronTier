package io.github.danix29.irontier.domain.social

import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.routine.VolumePlanner
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** @property weeklySets effective sets each member should aim for this week. */
data class WeakPoint(val muscle: MuscleGroup, val weeklySets: Int) {
    companion object {
        /**
         * Muscle that lags most behind the rest of each member's own body, averaged over the group.
         * Comparing everyone with themselves keeps the strongest member from deciding for all.
         *
         * @param members scores of the ranked muscles of each person.
         * @return null when the group is balanced or there is not enough data.
         */
        fun detect(members: List<Map<MuscleGroup, Double>>): WeakPoint? {
            val active = members.filter { it.isNotEmpty() }
            // Muscles most of the group has not ranked are unknown, not weak.
            val comparable = MuscleGroup.entries.filter { muscle -> active.count { muscle in it } * 2 >= active.size }
            val relative = active.flatMap { scores ->
                val own = scores.filterKeys { it in comparable }
                val average = own.values.average()
                if (own.size < 2 || average == 0.0) emptyList() else own.map { it.key to it.value / average }
            }.groupBy({ it.first }, { it.second })

            val (muscle, level) = relative.mapValues { (_, values) -> values.sorted().average().rounded() }
                .entries.minWithOrNull(compareBy({ it.value }, { it.key })) ?: return null
            val deficit = 1 - level
            if (deficit < MIN_DEFICIT) return null
            val sets = VolumePlanner.MIN_WEEKLY_SETS + (deficit * SETS_PER_DEFICIT).roundToInt()
            return WeakPoint(muscle, sets.coerceAtMost(VolumePlanner.MAX_WEEKLY_SETS))
        }

        /** Absorbs floating point noise, so ties do not depend on the order of the members. */
        private fun Double.rounded(): Double = (this * 1e6).roundToLong() / 1e6

        // Own design choices.
        private const val MIN_DEFICIT = 0.02
        private const val SETS_PER_DEFICIT = 20
    }
}
