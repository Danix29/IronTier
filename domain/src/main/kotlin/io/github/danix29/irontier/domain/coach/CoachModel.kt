package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.catalog.MobilityCatalog
import io.github.danix29.irontier.domain.catalog.MobilityDrill
import io.github.danix29.irontier.domain.gym.GymProfile
import io.github.danix29.irontier.domain.gym.OccupancyReport
import io.github.danix29.irontier.domain.gym.SharedOccupancy
import io.github.danix29.irontier.domain.model.Equipment
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import io.github.danix29.irontier.domain.model.MuscleGroup
import io.github.danix29.irontier.domain.model.PerformedSet
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.recovery.MuscleRecovery
import io.github.danix29.irontier.domain.routine.ProgressionDecision
import io.github.danix29.irontier.domain.routine.RampSet
import io.github.danix29.irontier.domain.routine.RoutineExercise
import io.github.danix29.irontier.domain.routine.SetTarget
import java.time.DayOfWeek
import java.time.Instant

enum class Readiness { LOW, NORMAL, HIGH }

/** What the user tells the coach once.
 *
 * @property sessionMinutes null lets the session take what it needs.
 */
data class CoachSettings(val discomfort: Set<Joint> = emptySet(), val sessionMinutes: Int? = null) {
    init {
        require(sessionMinutes == null || sessionMinutes in MINUTES_RANGE) { "sessionMinutes must be in $MINUTES_RANGE" }
    }

    companion object {
        val MINUTES_RANGE = 15..180
    }
}

/**
 * What is only true today.
 *
 * @property isShort only the minimum session, R071, whatever the usual length is.
 */
data class TodayState(val readiness: Readiness = Readiness.NORMAL, val isPeakMode: Boolean = false, val isShort: Boolean = false)

/** Seconds of each part of a repetition: lowering, pause at the bottom, lifting and pause at the top. */
data class Tempo(val eccentric: Int, val bottom: Int, val concentric: Int, val top: Int) {
    init {
        require(listOf(eccentric, bottom, concentric, top).all { it in 0..9 }) { "each part must be in 0..9" }
        require(eccentric + concentric > 0) { "a repetition cannot be instant" }
    }

    val secondsPerRep: Int get() = eccentric + bottom + concentric + top

    override fun toString(): String = "$eccentric-$bottom-$concentric-$top"

    companion object {
        /** Null when the text is not a tempo. */
        fun parse(text: String): Tempo? {
            val parts = text.split('-').map { it.toIntOrNull()?.takeIf { part -> part in 0..9 } ?: return null }
            return if (parts.size == 4 && parts[0] + parts[2] > 0) Tempo(parts[0], parts[1], parts[2], parts[3]) else null
        }
    }
}

enum class Breathing {
    VALSALVA,
    EXHALE_ON_EFFORT,
    STEADY,
    ;

    companion object {
        /** Without knowing how heavy it will be. */
        fun usual(exercise: Exercise): Breathing = if (exercise.loadType == LoadType.DURATION) STEADY else EXHALE_ON_EFFORT
    }
}

/**
 * Why the coach changed something, or something worth knowing.
 *
 * @property rule identifier in docs/rutinas-100-mejoras.md.
 * @property text user-facing, in Spanish like the rest of the catalog data.
 */
data class CoachNote(val rule: String, val text: String)

/**
 * An exercise on its way through the engines.
 *
 * @property loadKg external load; null while it is unknown or when there is none.
 * @property loadFactor accumulated reductions, applied when the load is calculated.
 * @property isShifted today's repetition range is not the usual one, so usual days are not comparable.
 * @property isAtLimit few repetitions are possible, so no rule may ask for more, R086.
 * @property backOffKg load after the first set, when it is lower.
 * @property superset exercises with the same number are done in turns.
 * @property replaces what was planned before a substitution.
 */
data class CoachItem(
    val exercise: Exercise,
    val sets: Int,
    val target: SetTarget,
    val restSeconds: Int = 90,
    val loadKg: Double? = null,
    val targetAmount: Int = target.range.first,
    val decision: ProgressionDecision = ProgressionDecision.CALIBRATE,
    val loadFactor: Double = 1.0,
    val isShifted: Boolean = false,
    val isAtLimit: Boolean = false,
    val backOffKg: Double? = null,
    val tempo: Tempo? = null,
    val breathing: Breathing = Breathing.EXHALE_ON_EFFORT,
    val superset: Int? = null,
    val replaces: Exercise? = null,
    val notes: List<CoachNote> = emptyList(),
) {
    val traits: ExerciseTraits get() = ExerciseTraits.of(exercise)

    fun note(rule: String, text: String): CoachItem =
        if (notes.any { it.rule == rule }) this else copy(notes = notes + CoachNote(rule, text))

    /** The same work with another exercise. Its load has to be calculated again. */
    fun swap(other: Exercise, rule: String, reason: String): CoachItem =
        copy(exercise = other, loadKg = null, backOffKg = null, replaces = replaces ?: exercise).note(rule, reason)

    /** Moves the range of repetitions. Seconds stay, and so do the few repetitions of who cannot do more. */
    fun shiftReps(by: Int): CoachItem {
        if (exercise.loadType == LoadType.DURATION || by > 0 && isAtLimit) return this
        val range = (target.range.first + by).coerceAtLeast(1)..(target.range.last + by).coerceAtLeast(1)
        return copy(target = target.copy(range = range), isShifted = true)
    }

    fun withSets(count: Int): CoachItem = copy(sets = count.coerceIn(RoutineExercise.SETS_RANGE))

    fun withRir(rir: Int): CoachItem = copy(target = target.copy(rir = rir.coerceIn(PerformedSet.RIR_RANGE)))

    fun toRoutineExercise() = RoutineExercise(exercise.id, sets, target, restSeconds, loadKg, tempo, superset)
}

/**
 * Everything the engines look at. The same context always gives the same routine.
 *
 * @property hour local hour of the day.
 * @property reports what the user has seen in the gym on other days.
 * @property sharedOccupancy what others have seen, only with the online mode on.
 * @property trainingDates every training day ever; [history] only covers the last weeks.
 * @property occupancy expected occupancy of the gym now, 0-100; null when unknown.
 * @property occurrence how many times the kind of day appears earlier in the week.
 */
class CoachContext(
    val profile: UserProfile,
    val age: Int,
    val now: Instant,
    val hour: Int,
    val history: List<PerformedSet>,
    val catalog: Map<String, Exercise>,
    val recovery: Map<MuscleGroup, MuscleRecovery> = emptyMap(),
    val marks: List<BaselineMark> = emptyList(),
    val gym: GymProfile = GymProfile.complete("default", "Gimnasio"),
    val occupancy: Int? = null,
    val settings: CoachSettings = CoachSettings(),
    val today: TodayState = TodayState(),
    val occurrence: Int = 0,
    val equipment: Set<Equipment> = Equipment.entries.toSet(),
    val drills: List<MobilityDrill> = MobilityCatalog.drills,
    trainingDates: List<Instant>? = null,
    val dayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val reports: List<OccupancyReport> = emptyList(),
    val sharedOccupancy: List<SharedOccupancy> = emptyList(),
) {
    /** Occupancy to plan for. Whoever turns the rush hour mode on sees more people than any forecast. */
    val expectedOccupancy: Int get() = if (today.isPeakMode) maxOf(occupancy ?: 0, RUSH_OCCUPANCY) else occupancy ?: 0

    val trainingDates: List<Instant> = (trainingDates ?: history.map { it.completedAt }).sorted()

    /** Sets of an exercise by session, oldest first. */
    val sessions: Map<String, List<List<PerformedSet>>> by lazy {
        history.groupBy { it.exerciseId }.mapValues { (_, sets) ->
            sets.groupBy { it.sessionId }.values.sortedBy { session -> session.maxOf { it.completedAt } }
        }
    }

    /** Best known one-repetition maximum of each exercise, body weight included. */
    val maxes: Map<String, Double> by lazy { LoadMath.knownMaxes(this) }

    fun sessionsOf(exercise: Exercise): List<List<PerformedSet>> = sessions[exercise.id].orEmpty()

    private companion object {
        const val RUSH_OCCUPANCY = 90
    }
}

/** @property seconds estimated length of everything above. */
data class CoachedWarmUp(
    val cardioMinutes: Int,
    val drills: List<MobilityDrill>,
    val ramps: List<RampSet>,
    val coolDown: List<String>,
    val seconds: Int,
)

data class SessionTime(val warmUpSeconds: Int, val workSeconds: Int, val restSeconds: Int, val setupSeconds: Int) {
    val totalSeconds: Int get() = warmUpSeconds + workSeconds + restSeconds + setupSeconds
    val totalMinutes: Int get() = (totalSeconds + 59) / 60
}

/** @property advice notes about the whole day. */
data class CoachedDay(
    val items: List<CoachItem>,
    val warmUp: CoachedWarmUp,
    val time: SessionTime,
    val advice: List<CoachNote>,
) {
    fun toRoutineExercises(): List<RoutineExercise> = items.map { it.toRoutineExercise() }
}

/** 62.5 as "62,5" and 60.0 as "60", without the locale classes that only exist on the JVM. */
internal fun formatKg(value: Double): String {
    val hundredths = kotlin.math.round(value * 100).toLong()
    val decimals = (hundredths % 100).toString().padStart(2, '0').trimEnd('0')
    return if (decimals.isEmpty()) "${hundredths / 100}" else "${hundredths / 100},$decimals"
}
