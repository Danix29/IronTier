package io.github.danix29.irontier.domain.gym

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.model.Exercise
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import kotlin.math.pow

enum class OccupancyLevel(val percent: Int) { EMPTY(15), NORMAL(50), FULL(95) }

/** What the user saw on arriving. */
data class OccupancyReport(
    val gymId: String,
    val dayOfWeek: DayOfWeek,
    val hour: Int,
    val level: OccupancyLevel,
    val reportedAt: Instant,
) {
    init {
        require(hour in 0..23) { "hour must be in 0..23, was $hour" }
    }
}

/** What everyone with the online mode on has reported about an hour, added up and without names. */
data class SharedOccupancy(val gymId: String, val dayOfWeek: DayOfWeek, val hour: Int, val percent: Int, val reports: Int) {
    init {
        require(hour in 0..23 && percent in 0..100 && reports > 0) { "invalid shared occupancy" }
    }
}

/** Expected occupancy: the curve of the gym corrected by what the user and others have seen. */
class CrowdModel(
    private val gym: GymProfile,
    private val reports: List<OccupancyReport>,
    private val now: Instant,
    private val shared: List<SharedOccupancy> = emptyList(),
) {
    /** 0-100, or null when the gym is closed or nothing is known about that hour. */
    fun occupancy(day: DayOfWeek, hour: Int): Int? {
        if (hour !in 0 until GymProfile.HOURS || gym.hours.isNotEmpty() && gym.hours[day]?.contains(hour) != true) return null
        val prior = gym.crowd[day]?.get(hour)
        var weight = if (prior == null) 0.0 else PRIOR_WEIGHT
        var total = weight * (prior ?: 0)
        shared.firstOrNull { it.gymId == gym.id && it.dayOfWeek == day && it.hour == hour }?.let {
            val share = minOf(it.reports, MAX_SHARED_WEIGHT).toDouble()
            weight += share
            total += share * it.percent
        }
        for (report in reports) {
            if (report.gymId != gym.id || report.dayOfWeek != day) continue
            val closeness = when (kotlin.math.abs(report.hour - hour)) {
                0 -> 1.0
                1 -> NEIGHBOUR_WEIGHT
                else -> continue
            }
            val days = Duration.between(report.reportedAt, now).toDays().coerceAtLeast(0)
            val share = closeness * 0.5.pow(days / HALF_LIFE_DAYS)
            weight += share
            total += share * report.level.percent
        }
        return if (weight == 0.0) null else (total / weight).toInt()
    }

    private companion object {
        const val PRIOR_WEIGHT = 3.0

        /** Many opinions count more than the starting curve, but never silence what the user sees. */
        const val MAX_SHARED_WEIGHT = 9
        const val NEIGHBOUR_WEIGHT = 0.5
        const val HALF_LIFE_DAYS = 90.0
    }
}

enum class TimeVerdict { OPTIMAL, MODERATE, SATURATED }

/** @property wait expected queue for the exercises of the routine, from 0 to 1. */
data class HourOutlook(val hour: Int, val occupancy: Int, val wait: Double, val verdict: TimeVerdict)

/**
 * @property now null while the gym is closed or its occupancy is unknown.
 * @property hours the rest of today's opening hours, starting with the current one.
 * @property best start of the calmest hours that leave time for the whole session, best first.
 * @property bottleneck the most disputed station of the routine.
 */
data class TimeAdvice(val now: HourOutlook?, val hours: List<HourOutlook>, val best: List<HourOutlook>, val bottleneck: Station?)

/** Tells whether this is a good moment for a given routine. The same hour may suit abdominals and not a bench press. */
class TrainingTimeAdvisor {
    /** @param sets exercises of the routine with their number of sets. */
    fun advise(
        sets: List<Pair<Exercise, Int>>,
        gym: GymProfile,
        crowd: CrowdModel,
        day: DayOfWeek,
        hour: Int,
        minutes: Int,
    ): TimeAdvice {
        val opening = gym.hours[day]
        val stations = sets.map { (exercise, count) -> ExerciseTraits.of(exercise).station to count }
        val bottleneck = stations.map { it.first }.maxByOrNull { gym.contentionOf(it) }
        if (opening == null) return TimeAdvice(null, emptyList(), emptyList(), bottleneck)
        val outlooks = (maxOf(hour, opening.opens) until opening.closes).mapNotNull { candidate ->
            crowd.occupancy(day, candidate)?.let { outlook(candidate, it, stations, gym) }
        }
        val length = ((minutes + 59) / 60).coerceAtLeast(1)
        val best = outlooks
            .filter { it.hour + length <= opening.closes }
            .sortedWith(compareBy({ start -> outlooks.filter { it.hour in start.hour until start.hour + length }.map { it.wait }.average() }, { it.hour }))
            .take(MAX_SUGGESTIONS)
        return TimeAdvice(outlooks.firstOrNull { it.hour == hour }, outlooks, best, bottleneck)
    }

    private fun outlook(hour: Int, occupancy: Int, stations: List<Pair<Station, Int>>, gym: GymProfile): HourOutlook {
        val total = stations.sumOf { it.second }
        val wait = if (total == 0) 0.0 else stations.sumOf { (station, sets) -> wait(gym, station, occupancy) * sets } / total
        val worst = stations.maxOfOrNull { (station, _) -> wait(gym, station, occupancy) } ?: 0.0
        return HourOutlook(hour, occupancy, wait, verdictOf(wait, worst))
    }

    companion object {
        private const val QUEUE_EXPONENT = 1.5
        private const val MODERATE_WAIT = 0.50
        private const val SATURATED_WAIT = 0.70
        private const val MAX_SUGGESTIONS = 3

        /** Queues grow faster than people: with half the occupancy there is almost always a free station. */
        fun wait(gym: GymProfile, station: Station, occupancy: Int): Double =
            (occupancy.coerceIn(0, 100) / 100.0).pow(QUEUE_EXPONENT) * gym.contentionOf(station)

        /** @param worst wait of the most disputed station: a routine with one long queue is not optimal however short the rest are. */
        fun verdictOf(wait: Double, worst: Double = wait): TimeVerdict = when {
            wait < MODERATE_WAIT && worst < SATURATED_WAIT -> TimeVerdict.OPTIMAL
            wait < SATURATED_WAIT -> TimeVerdict.MODERATE
            else -> TimeVerdict.SATURATED
        }
    }
}
