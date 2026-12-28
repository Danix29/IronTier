package io.github.danix29.irontier.domain.coach

import io.github.danix29.irontier.domain.model.Exercise
import io.github.danix29.irontier.domain.routine.RoutineExercise

/**
 * Turns what to train into exactly how to do it today. Every step is a pure function, so the same day and the same
 * context always give the same result.
 */
class RoutineCoach {
    /** A day of the generated plan: the coach may change anything. */
    fun coach(exercises: List<CoachItem>, context: CoachContext): CoachedDay {
        val phase = Periodizer.phase(context)
        var items = AdherenceCoach.stabilize(exercises, phase, context)
        items = GymLogistics.replaceMissing(items, context)
        items = CalisthenicsLadder.steps(items, context)
        items = JointGuard.protect(items, context)
        items = JointGuard.limitAxial(items, context)
        items = GymLogistics.avoidQueues(items, context)
        items = BalanceEngine.order(items, context) // R006 needs to know which compound really goes first.
        items = Periodizer.apply(items, phase, context)
        items = items.map { item ->
            item.let { BiometricAdapter.adaptVolume(it, context) }
                .let { JointGuard.limitShear(it) }
                .let { Autoregulator.applyReadiness(it, context.today.readiness) }
                .let { Autoregulator.applyTrend(it, context) }
                .let { Autoregulator.applyFatigue(it, context) }
                .let { Autoregulator.applyFailureHabit(it, context) }
                .let { BiometricAdapter.protectYouth(it, context) }
        }
        items = JointGuard.limitSpike(items, context)
        val capped = Autoregulator.capWeeklyVolume(items, context)
        items = if (capped.size == items.size) capped else BalanceEngine.order(capped, context)
        items = items.map { it.copy(restSeconds = BiometricAdapter.restSeconds(it, context)) }
        items = items.map { detail(it, context) }

        val minutes = minutesOf(context)
        if (minutes != null && minutes <= MINIMUM_SESSION_MINUTES) items = AdherenceCoach.minimum(items)
        items = GymLogistics.fit(items, minutes, WarmUpDesigner.design(items, context).seconds, context)
        return finish(items, context, advice(phase, context))
    }

    /** A routine written by the user: everything stays as it is, except busy stations in rush hour mode. */
    fun detailOnly(exercises: List<CoachItem>, context: CoachContext): CoachedDay =
        finish(GymLogistics.avoidQueues(exercises, context).map { detail(it, context) }, context, emptyList())

    /** Up to three equivalents for a busy station, with their load already calculated. */
    fun substitutes(item: CoachItem, taken: Set<String>, context: CoachContext): List<CoachItem> =
        SubstituteFinder.find(item.exercise, context, taken) { _, traits ->
            traits.station != item.traits.station && JointGuard.allows(item, traits, context)
        }
            .filter { it.id != item.replaces?.id }
            .take(MAX_SUBSTITUTES)
            .map { swap(item, it, context) }

    fun swap(item: CoachItem, other: Exercise, context: CoachContext): CoachItem {
        val kept = item.copy(notes = emptyList(), loadFactor = 1.0)
        return detail(kept.swap(other, "R047", "En lugar de ${item.exercise.name}."), context)
    }

    /** The day again after the user changed some exercise. */
    fun refresh(items: List<CoachItem>, context: CoachContext, advice: List<CoachNote>): CoachedDay = finish(items, context, advice)

    private fun detail(item: CoachItem, context: CoachContext): CoachItem = LoadMath.assign(item, context)
        .let { it.copy(tempo = BiometricAdapter.tempo(it, context), breathing = BiometricAdapter.breathing(it, context)) }
        .let { JointGuard.protectTendon(it, context) }
        .let { BalanceEngine.describe(it) }
        .let { AdherenceCoach.encourage(it, context) }

    private fun finish(items: List<CoachItem>, context: CoachContext, advice: List<CoachNote>): CoachedDay {
        val warmUp = WarmUpDesigner.design(items, context)
        return CoachedDay(items, warmUp, GymLogistics.time(items, warmUp.seconds, context), advice)
    }

    /** R071: the short session of a bad day does not change the usual length. */
    private fun minutesOf(context: CoachContext): Int? {
        val usual = context.settings.sessionMinutes
        return if (context.today.isShort) minOf(usual ?: MINIMUM_SESSION_MINUTES, MINIMUM_SESSION_MINUTES) else usual
    }

    private fun advice(phase: BlockPhase, context: CoachContext): List<CoachNote> = buildList {
        when {
            Autoregulator.needsDeload(context) ->
                add(CoachNote("R014", "Varios ejercicios van a menos a la vez: esta semana toca descargar."))
            phase.isReturn -> add(CoachNote("R008", "Vuelves tras un parón: esta semana, menos series."))
            phase.isDeload -> add(CoachNote("R003", "Semana de descarga: sal con ganas de más."))
            else -> add(CoachNote("R001", "Semana ${phase.week} de ${phase.length} del bloque."))
        }
        val isLong = (minutesOf(context) ?: Int.MAX_VALUE) > MINIMUM_SESSION_MINUTES
        if (isLong && AdherenceCoach.suggestsMinimum(context)) {
            add(CoachNote("R071", "Si hoy cuesta, activa la sesión corta: tres básicos y a casa."))
        }
    }

    companion object {
        const val MINIMUM_SESSION_MINUTES = 25
        private const val MAX_SUBSTITUTES = 3

        fun itemOf(planned: RoutineExercise, exercise: Exercise) =
            CoachItem(exercise, planned.sets, planned.target, planned.restSeconds)
    }
}
