package io.github.danix29.irontier.web

import androidx.lifecycle.SavedStateHandle
import io.github.danix29.irontier.domain.nutrition.NutritionCalculator
import io.github.danix29.irontier.domain.recovery.RecoveryCalculator
import io.github.danix29.irontier.domain.routine.ProgressionEngine
import io.github.danix29.irontier.domain.routine.RoutineGenerator
import io.github.danix29.irontier.domain.session.ObserveActiveWorkout
import io.github.danix29.irontier.domain.tier.TierCalculator
import io.github.danix29.irontier.domain.usecase.CelebrateRanks
import io.github.danix29.irontier.domain.usecase.FindSubstitutes
import io.github.danix29.irontier.domain.usecase.GenerateWeeklyPlan
import io.github.danix29.irontier.domain.usecase.LoadCoachContext
import io.github.danix29.irontier.domain.usecase.ObserveAnatomyMap
import io.github.danix29.irontier.domain.usecase.ObserveNutritionDay
import io.github.danix29.irontier.domain.usecase.PrepareWorkout
import io.github.danix29.irontier.presentation.gym.GymViewModel
import io.github.danix29.irontier.presentation.marks.MarksViewModel
import io.github.danix29.irontier.presentation.nutrition.AddFoodViewModel
import io.github.danix29.irontier.presentation.nutrition.NutritionViewModel
import io.github.danix29.irontier.presentation.nutrition.RecipesViewModel
import io.github.danix29.irontier.presentation.profile.ProfileViewModel
import io.github.danix29.irontier.presentation.routines.RoutineEditorViewModel
import io.github.danix29.irontier.presentation.session.SessionViewModel
import io.github.danix29.irontier.presentation.train.TrainViewModel
import io.github.danix29.irontier.presentation.workout.WorkoutViewModel
import java.time.Clock
import java.time.ZoneId

/** What Hilt does on Android: the domain and the view models of the app, over [store]. */
internal class Graph(val store: WebStore, val rest: WebRestTimer, val clock: Clock, val zone: ZoneId) {
    private val contexts = LoadCoachContext(store, store, store, store, store, store, store, store, RecoveryCalculator(), clock, zone)
    val observeMap = ObserveAnatomyMap(store, store, store, store, TierCalculator(), RecoveryCalculator(), clock)
    val celebrateRanks = CelebrateRanks(store)
    private val generatePlan = GenerateWeeklyPlan(store, store, store, store, store, TierCalculator(), RoutineGenerator(), clock)
    private val prepare = PrepareWorkout(contexts, generatePlan, store, store)
    private val observeDay = ObserveNutritionDay(store, store, store, NutritionCalculator(), zone)
    private val observeWorkout = ObserveActiveWorkout(store, store, store, store, ProgressionEngine(), clock)

    fun profile() = ProfileViewModel(store, clock)

    fun marks() = MarksViewModel(store, store, store, clock)

    fun gym() = GymViewModel(store, store)

    fun train() = TrainViewModel(generatePlan, observeMap, store, store, store, clock)

    fun workout() = WorkoutViewModel(prepare, store, store, store, store, store, store, store)

    fun session() = SessionViewModel(observeWorkout, store, store, rest, Offline, Offline, Offline, clock, FindSubstitutes(contexts))

    fun nutrition() = NutritionViewModel(store, store, observeDay, clock, zone)

    fun addFood(destination: Any) = AddFoodViewModel(SavedStateHandle(destination), store, store, clock)

    fun recipes(destination: Any) = RecipesViewModel(SavedStateHandle(destination), observeDay, store, store, clock)

    fun routineEditor(destination: Any) = RoutineEditorViewModel(SavedStateHandle(destination), store, store, store)
}
