package io.github.danix29.irontier.presentation.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.presentation.nav.FoodDestination
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * @property query what [foods] answer to, which may be a little behind what is being typed.
 * @property foods the ones that match, or the last ones used while nothing is written.
 * @property added names of what has been logged since opening the screen.
 */
data class AddFoodState(
    val slot: MealSlot,
    val query: String,
    val foods: List<Food>,
    val meals: List<SavedMeal>,
    val added: List<String>,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AddFoodViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val foods: FoodRepository,
    private val diary: DiaryRepository,
    private val clock: Clock,
) : ViewModel() {
    private val destination = FoodDestination.from(savedState)
    private val date = LocalDate.ofEpochDay(destination.epochDay)
    private val slot = MealSlot.valueOf(destination.slot)
    private val query = MutableStateFlow("")
    private val added = MutableStateFlow(emptyList<String>())

    /** Repeated when a food is created or logged, so it shows up among the results or the last ones used. */
    private val found: Flow<Pair<String, List<Food>>> = combine(query, foods.foods, added) { query, _, _ -> query }.mapLatest { text ->
        text to if (text.isBlank()) foods.recentFoods(RECENT) else foods.search(text, RESULTS)
    }

    val state: StateFlow<AddFoodState?> = combine(found, diary.meals, added) { (text, found), meals, added ->
        AddFoodState(slot, text, found, meals, added)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun search(text: String) {
        query.value = text
    }

    fun log(food: Food, grams: Double) {
        viewModelScope.launch {
            diary.log(listOf(FoodEntry.of(food, grams, date, slot, clock.instant())))
            added.update { it + food.name }
        }
    }

    fun log(meal: SavedMeal, catalog: Map<String, Food>) {
        val entries = meal.items.mapNotNull { item ->
            catalog[item.foodId]?.let { FoodEntry.of(it, item.grams, date, slot, clock.instant()) }
        }
        viewModelScope.launch {
            diary.log(entries)
            added.update { it + meal.name }
        }
    }

    val catalog: StateFlow<Map<String, Food>> = foods.foods.mapLatest { all -> all.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun save(food: Food) {
        viewModelScope.launch { foods.saveFood(food) }
    }

    fun delete(food: Food) {
        viewModelScope.launch { foods.deleteFood(food.id) }
    }

    fun delete(meal: SavedMeal) {
        viewModelScope.launch { diary.deleteMeal(meal.id) }
    }

    private companion object {
        const val RECENT = 20
        const val RESULTS = 40
    }
}
