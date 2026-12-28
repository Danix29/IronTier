package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.catalog.Joint
import io.github.danix29.irontier.domain.catalog.MovementPattern
import java.time.Duration

/** Keeps joints out of trouble. General precautions for healthy people, not treatment. Rules R031-R040. */
object JointGuard {
    private const val LIGHTER = 0.8
    private const val LONGER_REPS = 4
    private const val MIN_SHEAR_REPS = 12
    private const val SHEAR_REPS_WIDTH = 3
    private const val AXIAL_CARE_AGE = 50
    private const val PRESSURE_CARE_AGE = 60
    private const val SLOW_ECCENTRIC = 4
    private const val MAX_INCREASE = 1.10
    private const val MAX_VOLUME_RATIO = 1.5
    private const val MIN_SETS = 2
    private val ARM_PATTERNS = setOf(MovementPattern.ELBOW_FLEXION, MovementPattern.ELBOW_EXTENSION, MovementPattern.GRIP)

    /** R031, R032 and R033: another exercise if there is one that spares the joint, or else a gentler version. */
    fun protect(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        val sore = context.settings.discomfort
        if (sore.isEmpty()) return items
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        return items.map { item ->
            if (item.traits.stressed.none { it in sore }) return@map item
            val other = SubstituteFinder.find(item.exercise, context, taken) { _, traits -> traits.stressed.none { it in sore } }
                .firstOrNull()
            if (other != null) {
                taken += other.id
                item.swap(other, "R031", "En lugar de ${item.exercise.name}, que carga la zona con molestia.")
            } else {
                val range = item.target.range.first + LONGER_REPS..item.target.range.last + LONGER_REPS
                item.copy(loadFactor = item.loadFactor * LIGHTER, target = item.target.copy(range = range), isShifted = true)
                    .note("R032", "Menos peso y más repeticiones por la molestia. Si duele, déjalo.")
            }
        }
    }

    /** R034. */
    fun limitShear(item: CoachItem): CoachItem {
        if (item.traits.pattern != MovementPattern.KNEE_EXTENSION || item.target.range.first >= MIN_SHEAR_REPS) return item
        val range = MIN_SHEAR_REPS..maxOf(item.target.range.last, MIN_SHEAR_REPS + SHEAR_REPS_WIDTH)
        return item.copy(target = item.target.copy(range = range))
    }

    /** R035: the most demanding one stays and the others become versions that do not load the spine. */
    fun limitAxial(items: List<CoachItem>, context: CoachContext): List<CoachItem> {
        if (context.age <= AXIAL_CARE_AGE && Joint.LOWER_BACK !in context.settings.discomfort) return items
        val kept = items.filter { it.traits.isAxial }.maxByOrNull { it.traits.neuralDemand } ?: return items
        val taken = items.mapTo(mutableSetOf()) { it.exercise.id }
        return items.mapNotNull { item ->
            if (!item.traits.isAxial || item === kept) return@mapNotNull item
            SubstituteFinder.find(item.exercise, context, taken) { _, traits -> !traits.isAxial }.firstOrNull()?.let { other ->
                taken += other.id
                item.swap(other, "R035", "En lugar de ${item.exercise.name}: hoy ya hay un ejercicio que carga la columna.")
            }
        }
    }

    /** R036: holding the breath raises blood pressure. */
    fun avoidsBreathHolding(context: CoachContext): Boolean = context.age >= PRESSURE_CARE_AGE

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
        fun setsWithin(days: Long) = context.history.count { Duration.between(it.completedAt, context.now) < Duration.ofDays(days) }
        val hasBaseline = context.history.any { Duration.between(it.completedAt, context.now) >= Duration.ofDays(21) }
        val average = setsWithin(28) / 4.0
        if (!hasBaseline || setsWithin(7) <= average * MAX_VOLUME_RATIO) return items
        return items.map {
            it.withSets(maxOf(it.sets - 1, minOf(it.sets, MIN_SETS)))
                .note("R040", "Esta semana has subido mucho el volumen: hoy, una serie menos.")
        }
    }
}
