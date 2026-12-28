package io.github.danix29.irontier.presentation.nutrition

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.FoodEntry
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.SavedMeal
import io.github.danix29.irontier.domain.repository.DiaryRepository
import io.github.danix29.irontier.domain.repository.FoodRepository
import io.github.danix29.irontier.presentation.components.ButtonShape
import io.github.danix29.irontier.presentation.components.Hint
import io.github.danix29.irontier.presentation.components.IconAction
import io.github.danix29.irontier.presentation.components.IronIcons
import io.github.danix29.irontier.presentation.components.IronScreen
import io.github.danix29.irontier.presentation.components.IronSheet
import io.github.danix29.irontier.presentation.components.Loading
import io.github.danix29.irontier.presentation.components.MainButton
import io.github.danix29.irontier.presentation.components.NumberDialog
import io.github.danix29.irontier.presentation.components.NumberField
import io.github.danix29.irontier.presentation.components.QuietButton
import io.github.danix29.irontier.presentation.components.SectionTitle
import io.github.danix29.irontier.presentation.components.Segmented
import io.github.danix29.irontier.presentation.components.Stepper
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.nav.FoodDestination
import io.github.danix29.irontier.presentation.theme.IronColors
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt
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

class AddFoodActions(
    val search: (String) -> Unit = {},
    val log: (Food, Double) -> Unit = { _, _ -> },
    val logMeal: (SavedMeal) -> Unit = {},
    val save: (Food) -> Unit = {},
    val delete: (Food) -> Unit = {},
    val deleteMeal: (SavedMeal) -> Unit = {},
)

@Composable
fun AddFoodRoute(onRecipes: () -> Unit, onBack: () -> Unit, viewModel: AddFoodViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val catalog by viewModel.catalog.collectAsStateWithLifecycle()
    val current = state ?: return Loading()
    AddFoodScreen(
        current,
        AddFoodActions(viewModel::search, viewModel::log, { viewModel.log(it, catalog) }, viewModel::save, viewModel::delete, viewModel::delete),
        onRecipes,
        onBack,
    )
}

@Composable
fun AddFoodScreen(state: AddFoodState, actions: AddFoodActions, onRecipes: () -> Unit, onBack: () -> Unit) {
    var chosen by remember { mutableStateOf<Food?>(null) }
    var form by remember { mutableStateOf<FoodForm?>(null) }
    // Kept here and not in the ViewModel, so fast typing never waits for the search.
    var query by rememberSaveable { mutableStateOf("") }
    val search = { text: String ->
        query = text
        actions.search(text)
    }
    val isSearching = query.isNotBlank()

    IronScreen(
        Modifier.imePadding(),
        title = stringResource(R.string.add_food_to, stringResource(state.slot.label)),
        onBack = onBack,
        actions = {
            if (state.added.isNotEmpty()) Hint(stringResource(R.string.food_added, state.added.joinToString()), color = IronColors.Chalk)
            OutlinedTextField(
                query,
                search,
                Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_food)) },
                singleLine = true,
                shape = ButtonShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
            if (!isSearching) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuietButton(stringResource(R.string.recipes), onRecipes, Modifier.weight(1f))
                    QuietButton(stringResource(R.string.food_create), { form = FoodForm() }, Modifier.weight(1f))
                }
                if (state.added.isNotEmpty()) MainButton(stringResource(R.string.done), onBack)
            }
        },
    ) {
        if (isSearching) {
            items(state.foods, key = { it.id }) { FoodRow(it, { chosen = it }) }
            if (state.foods.isEmpty() && state.query == query) {
                item { Hint(stringResource(R.string.food_empty)) }
                item {
                    QuietButton(stringResource(R.string.food_create), { form = FoodForm(name = query.trim()) }, Modifier.fillMaxWidth())
                }
            }
        } else {
            favourites(state.meals, actions)
            if (state.foods.isEmpty()) {
                item { Hint(stringResource(R.string.food_start)) }
            } else {
                item { SectionTitle(stringResource(R.string.food_recent)) }
                items(state.foods, key = { it.id }) { FoodRow(it, { chosen = it }) }
            }
        }
    }
    chosen?.let { food ->
        AmountSheet(
            food = food,
            onAdd = {
                actions.log(food, it)
                search("")
            },
            onEdit = if (food.isCustom) ({ form = FoodForm.of(food) }) else null,
            onDismiss = { chosen = null },
        )
    }
    form?.let { current ->
        FoodSheet(current, { form = it }, actions.save, { id -> state.foods.firstOrNull { it.id == id }?.let(actions.delete) }, { form = null })
    }
}

private fun LazyListScope.favourites(meals: List<SavedMeal>, actions: AddFoodActions) {
    if (meals.isEmpty()) return
    item { SectionTitle(stringResource(R.string.food_favourites)) }
    items(meals, key = { "meal_" + it.id }) { meal ->
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(ButtonShape).clickable { actions.logMeal(meal) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(meal.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconAction(IronIcons.Close, stringResource(R.string.remove_entry, meal.name), { actions.deleteMeal(meal) })
        }
    }
}

@Composable
private fun FoodRow(food: Food, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(ButtonShape).clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Text(food.name, style = MaterialTheme.typography.titleMedium)
        Hint(stringResource(R.string.food_per_100, formatDecimal(food.per100g.kcal), formatDecimal(food.per100g.protein)))
    }
}

/** By portions or by grams, with what it adds up to. */
@Composable
private fun AmountSheet(food: Food, onAdd: (Double) -> Unit, onEdit: (() -> Unit)?, onDismiss: () -> Unit) {
    var grams by rememberSaveable(food.id) { mutableStateOf(food.portionGrams) }
    var byPortions by rememberSaveable(food.id) { mutableStateOf(true) }
    var isTyping by rememberSaveable { mutableStateOf(false) }
    val unit = if (byPortions) food.portionGrams else 1.0
    val step = if (byPortions) food.portionGrams / 2 else GRAMS_STEP
    val label = stringResource(if (byPortions) R.string.portions else R.string.grams)
    val change = { changed: Double -> if (changed > 0 && changed <= Food.MAX_GRAMS) grams = changed }

    IronSheet(onDismiss) {
        item { Text(food.name, style = MaterialTheme.typography.headlineSmall) }
        item { Hint(nutrientsText(food.nutrients(grams))) }
        item {
            Segmented(
                listOf(true, false), byPortions, { stringResource(if (it) R.string.portions else R.string.grams) }, { byPortions = it },
                Modifier.padding(vertical = 8.dp),
            )
        }
        item {
            Stepper(label, formatDecimal(grams / unit), { change(grams - step) }, { change(grams + step) }, onEdit = { isTyping = true }, large = true)
            if (byPortions) Hint(stringResource(R.string.portion_detail, food.portionLabel, formatDecimal(food.portionGrams)))
        }
        item {
            MainButton(
                stringResource(R.string.add),
                {
                    onAdd(grams)
                    onDismiss()
                },
                Modifier.padding(top = 12.dp),
            )
            if (onEdit != null) {
                QuietButton(
                    stringResource(R.string.food_edit),
                    {
                        onDismiss()
                        onEdit()
                    },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                )
            }
        }
    }
    if (isTyping) {
        NumberDialog(
            label, formatDecimal(grams / unit), { it > 0 && it * unit <= Food.MAX_GRAMS }, { grams = it * unit }, { isTyping = false },
        )
    }
}

@Composable
private fun FoodSheet(
    form: FoodForm,
    onChange: (FoodForm) -> Unit,
    onSave: (Food) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val food = form.toFood(stringResource(R.string.food_portion_label)) { "custom_" + UUID.randomUUID() }
    IronSheet(onDismiss) {
        item { Text(stringResource(if (form.id == null) R.string.food_create else R.string.food_edit), style = MaterialTheme.typography.headlineSmall) }
        item {
            OutlinedTextField(
                form.name,
                { onChange(form.copy(name = it.take(Food.MAX_NAME_LENGTH))) },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.food_name)) },
                singleLine = true,
                shape = ButtonShape,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
        }
        item { Hint(stringResource(R.string.food_label_hint), Modifier.padding(top = 8.dp)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(form.kcal, R.string.food_kcal, { onChange(form.copy(kcal = it)) }, Modifier.weight(1f), isDecimal = true)
                NumberField(form.protein, R.string.food_protein, { onChange(form.copy(protein = it)) }, Modifier.weight(1f), isDecimal = true)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(form.carbs, R.string.food_carbs, { onChange(form.copy(carbs = it)) }, Modifier.weight(1f), isDecimal = true)
                NumberField(form.fat, R.string.food_fat, { onChange(form.copy(fat = it)) }, Modifier.weight(1f), isDecimal = true)
            }
        }
        item { NumberField(form.portion, R.string.food_portion, { onChange(form.copy(portion = it)) }, Modifier.fillMaxWidth(), isDecimal = true) }
        item {
            MainButton(
                stringResource(R.string.save),
                {
                    food?.let(onSave)
                    onDismiss()
                },
                Modifier.padding(top = 12.dp),
                enabled = food != null,
            )
            if (form.id != null) {
                QuietButton(
                    stringResource(R.string.food_delete),
                    {
                        onDelete(form.id)
                        onDismiss()
                    },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    color = IronColors.Error,
                )
            }
        }
    }
}

@Composable
internal fun nutrientsText(nutrients: Nutrients): String = stringResource(
    R.string.nutrients_line,
    formatWhole(nutrients.kcal.roundToInt()),
    nutrients.protein.roundToInt(),
    nutrients.carbs.roundToInt(),
    nutrients.fat.roundToInt(),
)

private const val GRAMS_STEP = 10.0
