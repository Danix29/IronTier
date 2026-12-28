package io.github.danix29.irontier.presentation.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealPlanner
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.RecipeCatalog
import io.github.danix29.irontier.domain.nutrition.RecipeRecommender
import io.github.danix29.irontier.domain.nutrition.ScaledRecipe
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.domain.usecase.ObserveNutritionDay
import io.github.danix29.irontier.presentation.nav.RecipesDestination
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** @property target what this meal should bring. */
data class RecipesState(val slot: MealSlot, val target: Nutrients, val recipes: List<ScaledRecipe>)

@HiltViewModel
class RecipesViewModel @Inject constructor(
    savedState: SavedStateHandle,
    observeDay: ObserveNutritionDay,
    foods: FoodRepository,
    private val diary: DiaryRepository,
    private val clock: Clock,
) : ViewModel() {
    private val destination = RecipesDestination.from(savedState)
    private val date = LocalDate.ofEpochDay(destination.epochDay)
    private val slot = MutableStateFlow(MealSlot.valueOf(destination.slot))

    val state: StateFlow<RecipesState?> = combine(observeDay(date), foods.foods, slot) { day, foods, slot ->
        if (day == null) return@combine null
        val target = MealPlanner.targetFor(slot, day.remaining, day.intake.loggedSlots)
        RecipesState(slot, target, RecipeRecommender.recommend(target, slot, RecipeCatalog.recipes, foods.associateBy { it.id }, SHOWN))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun choose(slot: MealSlot) {
        this.slot.value = slot
    }

    fun log(recipe: ScaledRecipe, onDone: () -> Unit) {
        viewModelScope.launch {
            val grams = recipe.ingredients.sumOf { it.grams }
            diary.log(listOf(FoodEntry(date, slot.value, recipe.recipe.name, grams, recipe.nutrients, clock.instant())))
            onDone()
        }
    }

    private companion object {
        const val SHOWN = 5
    }
}
