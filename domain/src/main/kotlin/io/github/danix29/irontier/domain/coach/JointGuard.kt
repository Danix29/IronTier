package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.ExerciseTraits
import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.catalog.MovementPattern
import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.model.LoadType
import java.time.Duration
import kotlin.math.roundToInt

/** Keeps joints out of trouble. General precautions for healthy people, not treatment. Rules R031-R040. */
object JointGuard {
    private const val LIGHTER = 0.8
    private const val LONGER_REPS = 4
    private const val SHORTER_HOLD = 0.8
    private const val MIN_SHEAR_REPS = 12
    private const val SHEAR_REPS_WIDTH = 3
    private const val AXIAL_CARE_AGE = 50
    private const val PRESSURE_CARE_AGE = 60
    private const val SLOW_ECCENTRIC = 4
    private const val MAX_INCREASE = 1.10
    private const val MAX_VOLUME_RATIO = 1.5
    private const val MIN_SETS = 2
    private val ARM_PATTERNS = setOf(MovementPattern.ELBOW_FLEXION, MovementPattern.ELBOW_EXTENSION, MovementPattern.GRIP)

    /** Whether [other] may take the place of [item] without bringing back what the rules of this object avoid. */
    fun allows(item: CoachItem, other: ExerciseTraits, context: CoachContext): Boolean =
        other.stressed.none { it in context.settings.discomfort } && (!other.isAxial || item.traits.isAxial || !caresForSpine(context))

    private fun caresForSpine(context: CoachContext) = context.age > AXIAL_CARE_AGE || Joint.LOWER_BACK in context.settings.discomfort

    /** R031, R032 and R033: another exercise if there is one that spares the joint, or else a gentler version. */
    fun protect(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val sore = context.settings.discomfort
        if (sore.isEmpty()) return items
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        return items.map { item ->
            if (item.traits.stressed.none { it in sore }) return@map item
            fun find(pattern: MovementPattern? = null) =
                SubstituteFinder.find(item.exercise, context, taken, pattern) { _, traits -> traits.stressed.none { it in sore } }.firstOrNull()
            find()?.let { other ->
                taken += other.id
                return@map item.swap(other, "R031", "En lugar de ${item.exercise.name}, que carga la zona con molestia.")
            }
            if (Joint.SHOULDER in sore && item.traits.pattern == MovementPattern.VERTICAL_PUSH) {
                find(MovementPattern.HORIZONTAL_PUSH)?.let { other ->
                    taken += other.id
                    return@map item.swap(other, "R033", "En lugar de ${item.exercise.name}: con el hombro molesto, mejor empujar hacia delante.")
                }
            }
            gentler(item)
        }
    }

    /** R032. */
    private fun gentler(item: CoachItem): CoachItem {
        val lighter = item.copy(loadFactor = item.loadFactor * LIGHTER)
        if (item.exercise.loadType != LoadType.DURATION) {
            return lighter.shiftReps(LONGER_REPS).note("R032", "Menos peso y más repeticiones por la molestia. Si duele, déjalo.")
        }
        fun shorter(seconds: Int) = (seconds * SHORTER_HOLD).roundToInt().coerceAtLeast(1)
        return lighter.copy(target = item.target.copy(range = shorter(item.target.range.first)..shorter(item.target.range.last)))
            .note("R032", "Menos segundos por la molestia. Si duele, déjalo.")
    }

    /** R034. */
    fun limitShear(item: CoachItem): CoachItem {
        if (item.traits.pattern != MovementPattern.KNEE_EXTENSION || item.target.range.first >= MIN_SHEAR_REPS) return item
        val range = MIN_SHEAR_REPS..maxOf(item.target.range.last, MIN_SHEAR_REPS + SHEAR_REPS_WIDTH)
        return item.copy(target = item.target.copy(range = range))
    }

    /** R035: the most demanding one stays and the others become versions that do not load the spine. */
    fun limitAxial(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        if (!caresForSpine(context)) return items
        val kept = items.filter { it.traits.isAxial }.maxByOrNull { it.traits.neuralDemand } ?: return items
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        val removed = mutableListOf<Exercise>()
        val spared = items.mapNotNull { item ->
            if (!item.traits.isAxial || item === kept) return@mapNotNull item
            val other = SubstituteFinder.find(item.exercise, context, taken) { _, traits -> !traits.isAxial && allows(item, traits, context) }.firstOrNull()
            if (other == null) {
                removed += item.exercise
                return@mapNotNull null
            }
            taken += other.id
            item.swap(other, "R035", "En lugar de ${item.exercise.name}: hoy ya hay un ejercicio que carga la columna.")
        }
        if (removed.isEmpty()) return spared
        val names = removed.joinToString(" ni ") { it.name }
        return spared.map { if (it === kept) it.note("R035", "Hoy sin $names: con este ejercicio la columna ya tiene bastante.") else it }
    }

    /** R036: holding the breath raises blood pressure. */
    fun avoidsBreathHolding(age: Int): Boolean = age > PRESSURE_CARE_AGE

    /** R037. */
    fun protectTendon(item: CoachItem, context: CoachContext): CoachItem {
        val sore = context.settings.discomfort
        val tempo = item.tempo
        if (tempo == null || item.traits.pattern !in ARM_PATTERNS || (Joint.ELBOW !in sore && Joint.WRIST !in sore)) return item
        return item.copy(tempo = tempo.copy(eccentric = maxOf(tempo.eccentric, SLOW_ECCENTRIC)))
            .note("R037", "Baja en 4 segundos: el tendón lo tolera mejor.")
    }

    /** R038: pressing asks for a prepared shoulder blade. */
    fun needsShoulderPreparation(items: List<CoachItem>): Boolean = items.count { it.traits.pattern.isPush } >= 2

    /** R039: applies to calculated loads; the smallest jump of the equipment has its own rule, R055. */
    fun capIncrease(lastKg: Double, proposedKg: Double): Double = minOf(proposedKg, lastKg * MAX_INCREASE)

    /** R040: compares the last 7 days with the weekly average of the last 28. */
    fun limitSpike(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val ages = context.history.filter { it.isEffective }.map { Duration.between(it.completedAt, context.now) }
        fun setsWithin(days: Long) = ages.count { it < Duration.ofDays(days) }
        val hasBaseline = ages.any { it >= Duration.ofDays(21) && it < Duration.ofDays(28) }
        val average = setsWithin(28) / 4.0
        if (!hasBaseline || setsWithin(7) <= average * MAX_VOLUME_RATIO) return items
        return items.map {
            it.withSets(maxOf(it.sets - 1, minOf(it.sets, MIN_SETS)))
                .note("R040", "Esta semana has subido mucho el volumen: hoy, una serie menos.")
        }
    }
}
