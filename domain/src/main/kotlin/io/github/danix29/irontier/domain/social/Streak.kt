package io.github.danix29.irontier.domain.social

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Weekly, not daily, so rest days never break it.
 *
 * @property weeks consecutive weeks that reached the target.
 */
data class Streak(val weeks: Int, val daysThisWeek: Int, val target: Int) {
    companion object {
        /** @param verifiedDays days with a session opened by an accepted check-in. */
        fun of(verifiedDays: List<LocalDate>, target: Int, today: LocalDate): Streak {
            require(target > 0) { "target must be positive, was $target" }
            val daysByWeek = verifiedDays.filter { it <= today }.distinct().groupingBy { it.weekStart() }.eachCount()
            val thisWeek = today.weekStart()
            val daysThisWeek = daysByWeek[thisWeek] ?: 0

            var weeks = if (daysThisWeek >= target) 1 else 0
            var week = thisWeek.minusWeeks(1)
            while ((daysByWeek[week] ?: 0) >= target) {
                weeks++
                week = week.minusWeeks(1)
            }
            return Streak(weeks, daysThisWeek, target)
        }
    }
}

/** Monday of the same week. */
fun LocalDate.weekStart(): LocalDate = with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
