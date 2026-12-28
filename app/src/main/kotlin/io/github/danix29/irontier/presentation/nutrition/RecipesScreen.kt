package io.github.danix29.irontier.presentation.nutrition

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealPlanner
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.RecipeCatalog
import io.github.danix29.irontier.domain.nutrition.RecipeRecommender
import io.github.danix29.irontier.domain.nutrition.ScaledIngredient
import io.github.danix29.irontier.domain.nutrition.ScaledRecipe
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.domain.usecase.ObserveNutritionDay
import io.github.danix29.irontier.presentation.components.Choice
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.Panel
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.nav.RecipesDestination
import io.github.danix29.irontier.presentation.workout.TwoColumns
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt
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

@Composable
fun RecipesRoute(onBack: () -> Unit, viewModel: RecipesViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    RecipesScreen(current, viewModel::choose, { viewModel.log(it, onBack) }, onBack)
}

@Composable
fun RecipesScreen(state: RecipesState, onChoose: (MealSlot) -> Unit, onLog: (ScaledRecipe) -> Unit, onBack: () -> Unit) {
    var expanded by rememberSaveable(state.slot) { mutableStateOf<String?>(null) }
    IronScreen(
        title = stringResource(R.string.recipes),
        onBack = onBack,
        actions = {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealSlot.entries.forEach { Choice(stringResource(it.label), it == state.slot, { onChoose(it) }) }
            }
        },
    ) {
        if (state.recipes.isEmpty()) {
            item { Hint(stringResource(R.string.recipes_none)) }
        } else {
            val target = state.target
            item { Hint(stringResource(R.string.recipes_target, formatWhole(target.kcal.roundToInt()), target.protein.roundToInt())) }
        }
        items(state.recipes, key = { it.recipe.id }) { scaled ->
            val id = scaled.recipe.id
            RecipePanel(scaled, expanded == id, { expanded = if (expanded == id) null else id }, { onLog(scaled) })
        }
    }
}

@Composable
private fun RecipePanel(scaled: ScaledRecipe, isExpanded: Boolean, onToggle: () -> Unit, onLog: () -> Unit) {
    val recipe = scaled.recipe
    val nutrients = scaled.nutrients
    Panel(onClick = onToggle) {
        Text(recipe.name, style = MaterialTheme.typography.titleLarge)
        Hint(stringResource(R.string.recipe_summary, recipe.minutes, formatWhole(nutrients.kcal.roundToInt()), nutrients.protein.roundToInt()))
        AnimatedVisibility(isExpanded) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scaled.ingredients.forEach { TwoColumns(it.food.name, amountOf(it)) }
                recipe.steps.forEachIndexed { index, step ->
                    Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                }
                Hint(nutrientsText(nutrients))
                QuietButton(stringResource(R.string.recipe_log), onLog, Modifier.fillMaxWidth())
            }
        }
    }
}

/** "2 (120 g)" for what is counted by pieces and "80 g" for the rest. */
@Composable
private fun amountOf(ingredient: ScaledIngredient): String {
    val grams = formatDecimal(ingredient.grams)
    val unit = ingredient.unitGrams ?: return stringResource(R.string.recipe_grams, grams)
    return stringResource(R.string.recipe_units, (ingredient.grams / unit).roundToInt(), grams)
}
