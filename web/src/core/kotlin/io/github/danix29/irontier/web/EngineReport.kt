package io.github.danix29.irontier.web

import androidx.compose.ui.res.stringResource
import androidx.lifecycle.MainThread
import io.github.danix29.irontier.data.backup.BackupCodec
import io.github.danix29.irontier.domain.body.BaselineMark
import io.github.danix29.irontier.domain.body.BodyMeasurements
import io.github.danix29.irontier.domain.coach.LoadText
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.BiologicalSex
import io.github.danix29.irontier.domain.model.ExperienceLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.routine.Routine
import io.github.danix29.irontier.domain.session.Workout
import io.github.danix29.irontier.domain.usecase.WorkoutSource
import io.github.danix29.irontier.presentation.components.formatCountdown
import io.github.danix29.irontier.presentation.components.formatDay
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.nav.FoodDestination
import io.github.danix29.irontier.presentation.nav.RecipesDestination
import io.github.danix29.irontier.presentation.session.SessionState
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.round
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * A month of training, food and measurements, told as text. The same code has to say the same in the JVM, where Android
 * runs it, and in JavaScript: that is what makes the web app trustworthy without testing the whole domain twice.
 */
internal class EngineReport {
    private val lines = mutableListOf<String>()
    private val store = WebStore()
    private val start = Instant.parse("2026-11-30T17:30:00Z")

    /** The last line is the backup, in JSON. */
    suspend fun write(): String = withContext(MainThread) {
        formats()
        store.save(PROFILE)
        store.saveMark(BaselineMark("back_squat", start, 100.0, 5))
        store.saveMark(BaselineMark("bench_press", start, 72.5, 6))
        store.saveMark(BaselineMark("pull_up", start, 0.0, 9))
        for (session in 0 until SESSIONS) train(graphAt(start + Duration.ofHours(session * 41L)), session)
        val graph = graphAt(start + Duration.ofHours(SESSIONS * 41L))
        body(graph)
        food(graph)
        val snapshot = store.data.value
        lines += BackupCodec.encode(snapshot, graph.clock.instant())
        lines.joinToString("\n")
    }

    private fun graphAt(instant: Instant) = Clock.fixed(instant, ZoneOffset.UTC).let { Graph(store, WebRestTimer(it), it, ZoneOffset.UTC) }

    private fun formats() {
        val numbers = listOf(0.0, 0.125, 0.375, 1.005, 2.5, 62.5, 1234.567, 99.999, 1000000.0)
        lines += numbers.joinToString(" ") { formatDecimal(it) }
        lines += listOf(0, 999, 1234, 12345, -2500).joinToString(" ") { formatWhole(it) }
        lines += listOf(0L, 1, 59_001, 60_000, 754_300).joinToString(" ") { formatCountdown(Duration.ofMillis(it)) }
        lines += (0..13).joinToString(" ") { formatDay(LocalDate.of(2026, 1, 31).plusDays(it * 29L)) }
        lines += LocalDate.of(2024, 2, 29).let { "${it.plusYears(1)} ${it.minusYears(4)} ${it.plusDays(366)} ${it.toEpochDay()}" }
    }

    /** One session as the plan asks, with the last set of each exercise a repetition short. */
    private suspend fun train(graph: Graph, session: Int) {
        val plan = graph.train().run { state.first { it != null }.also { clear() } }!!
        val prepared = graph.workout().run {
            open(WorkoutSource.PlanDay(plan.suggestedDay))
            state.first { it != null }.also { clear() }
        }!!
        val day = prepared.prepared.day
        lines += "session $session ${graph.clock.instant()} day ${plan.suggestedDay} ${prepared.prepared.focus} ${day.time}"
        lines += day.warmUp.toString().substringBefore("ramps") + day.warmUp.ramps.joinToString { "${it.exerciseId} ${it.percent} ${it.reps} ${it.weightKg?.shown()}" }
        day.items.forEach { item ->
            val load = LoadText.of(item.exercise, item.loadKg, PROFILE.weightKg)
            lines += "  ${item.exercise.id} ${item.sets}x${item.target.range} rir ${item.target.rir} $load ${item.tempo} ${item.restSeconds}s " +
                "${item.superset} ${item.decision} ${item.notes.joinToString { it.rule }}"
        }
        if (session == 0) {
            lines += prepared.timing.hours.joinToString { "${it.hour} ${it.occupancy} ${it.wait.shown()} ${it.verdict}" }
            lines += prepared.prepared.substitutes(0).joinToString { "${it.exercise.id} ${it.loadKg?.shown()}" }
            store.save(Routine("Guardada", day.toRoutineExercises().map { it.copy(weightKg = null) }))
        }
        store.startSession(graph.clock.instant(), null, Workout("Sesión $session", day.toRoutineExercises()))
        val model = graph.session()
        repeat(day.items.sumOf { it.sets }) { count ->
            val before = store.data.value.sets.size
            val active = model.state.first { it is SessionState.Active && it.totalSets == count } as SessionState.Active
            if (active.current!!.done.size == active.current.plan.sets - 1) {
                val easier = active.draft!!.copy(amount = maxOf(1, active.draft.amount - 1))
                model.edit(easier)
                model.state.first { it is SessionState.Active && it.draft == easier }
            }
            model.logSet()
            store.data.first { it.sets.size > before }
        }
        model.clear()
        store.finishSession(store.activeSession.first()!!.id, graph.clock.instant() + Duration.ofMinutes(70))
    }

    private suspend fun body(graph: Graph) {
        val map = graph.observeMap().first()!!
        lines += "global ${stringResource(map.tiers.global.tier.label)} ${map.tiers.global.progressToNext.shown()}"
        map.tiers.muscles.forEach { (muscle, tier) ->
            val recovery = map.recovery.getValue(muscle)
            lines += "  $muscle ${tier.rank.tier} ${tier.rank.progressToNext.shown()} ${tier.weeklySets.shown()} ${tier.consistency.shown()} " +
                "${recovery.status} ${recovery.fatigue.shown()} ${recovery.hoursUntilRecovered.shown()}"
        }
    }

    private suspend fun food(graph: Graph) {
        val date = graph.clock.instant().atZone(graph.zone).toLocalDate()
        val adding = graph.addFood(FoodDestination(date.toEpochDay(), MealSlot.LUNCH.name))
        val found = store.search("pollo", 5) + store.search("platano", 3)
        lines += found.joinToString { it.id }
        adding.log(found.first(), 180.0)
        store.data.first { it.foodEntries.isNotEmpty() }
        adding.clear()
        val day = graph.nutrition().run { state.first { it != null }.also { clear() } }!!.day!!
        lines += "${day.plan.targetKcal} ${day.plan.protein} ${day.plan.carbs} ${day.plan.fat} ${day.plan.formula} ${day.water}"
        val recipes = graph.recipes(RecipesDestination(date.toEpochDay(), MealSlot.DINNER.name)).run { state.first { it != null }.also { clear() } }!!
        recipes.recipes.forEach { scaled ->
            lines += "  ${scaled.recipe.id} ${scaled.nutrients.kcal.shown()} ${scaled.nutrients.protein.shown()} " +
                scaled.ingredients.joinToString { "${it.food.id} ${it.grams.shown()}" }
        }
    }

    /** Doubles are written differently in each platform, and the last digits of a power may differ too. */
    private fun Double.shown(): String = formatDecimal(round(this * 100) / 100)

    private companion object {
        const val SESSIONS = 14
        val PROFILE = UserProfile(
            sex = BiologicalSex.MALE, birthDate = LocalDate.of(1998, 5, 17), weightKg = 78.4, heightCm = 181.0,
            experience = ExperienceLevel.INTERMEDIATE, goal = TrainingGoal.HYPERTROPHY, activity = ActivityLevel.MODERATE,
            trainingDaysPerWeek = 4, measurements = BodyMeasurements(38.0, 84.0),
        )
    }
}
