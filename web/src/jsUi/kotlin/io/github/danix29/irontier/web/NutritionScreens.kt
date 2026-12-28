package io.github.danix29.irontier.web

import io.github.danix29.irontier.R
import io.github.danix29.irontier.domain.model.ActivityLevel
import io.github.danix29.irontier.domain.model.TrainingGoal
import io.github.danix29.irontier.domain.model.UserProfile
import io.github.danix29.irontier.domain.nutrition.BmrFormula
import io.github.danix29.irontier.domain.nutrition.DailyIntake
import io.github.danix29.irontier.domain.nutrition.Food
import io.github.danix29.irontier.domain.nutrition.GramRange
import io.github.danix29.irontier.domain.nutrition.HydrationPlanner
import io.github.danix29.irontier.domain.nutrition.MealSlot
import io.github.danix29.irontier.domain.nutrition.NutritionPlan
import io.github.danix29.irontier.domain.nutrition.Nutrients
import io.github.danix29.irontier.domain.nutrition.SafetyAdjustment
import io.github.danix29.irontier.domain.nutrition.ScaledIngredient
import io.github.danix29.irontier.domain.nutrition.ScaledRecipe
import io.github.danix29.irontier.domain.usecase.NutritionDay
import io.github.danix29.irontier.presentation.components.formatDay
import io.github.danix29.irontier.presentation.components.formatDecimal
import io.github.danix29.irontier.presentation.components.formatWhole
import io.github.danix29.irontier.presentation.components.label
import io.github.danix29.irontier.presentation.nav.FoodDestination
import io.github.danix29.irontier.presentation.nav.RecipesDestination
import io.github.danix29.irontier.presentation.nutrition.AddFoodViewModel
import io.github.danix29.irontier.presentation.nutrition.FoodForm
import io.github.danix29.irontier.presentation.nutrition.NutritionViewModel
import io.github.danix29.irontier.presentation.nutrition.favouriteItems
import io.github.danix29.irontier.presentation.theme.IronColors
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun Ui.nutritionScreen(nutrition: NutritionViewModel) = scope("nutrition") {
    val state = nutrition.state.observed() ?: return@scope loading()
    var toFavourite by state<MealSlot?>(null)
    val day = state.day
    page(
        if (state.isToday) t(R.string.nav_nutrition) else formatDay(state.date),
        header = {
            iconButton(Icon.BACK, t(R.string.previous_day)) { nutrition.previousDay() }
            iconButton(Icon.FORWARD, t(R.string.next_day), !state.isToday) { nutrition.nextDay() }
        },
        actions = if (day == null) null else ({
            row("halves") {
                quietButton(t(R.string.what_to_eat)) { Navigator.open(Screen.Recipes(state.date, nutrition.currentSlot())) }
                mainButton(t(R.string.add_food)) { Navigator.open(Screen.Food(state.date, nutrition.currentSlot())) }
            }
        }),
    ) {
        if (day == null) {
            hint(t(R.string.nutrition_unavailable))
            return@page quietButton(t(R.string.update_profile)) { Navigator.open(Screen.Profile) }
        }
        intake(day)
        water(day, nutrition)
        MealSlot.entries.forEach { slot -> meal(slot, day.intake, nutrition, { Navigator.open(Screen.Food(state.date, slot)) }) { toFavourite = slot } }
        planDetail(day.plan, state.profile, nutrition)
    }
    toFavourite?.let { slot ->
        textDialog(t(R.string.favourite_name), t(slot.label), Food.MAX_NAME_LENGTH, { toFavourite = null }) { nutrition.saveMeal(it, slot) }
    }
}

private fun Ui.intake(day: NutritionDay) {
    val eaten = day.intake.total
    val left = day.plan.targetKcal - eaten.kcal.roundToInt()
    column("tight") {
        row("baseline") {
            text(formatWhole(abs(left)), "huge")
            hint(t(if (left >= 0) R.string.kcal_left else R.string.kcal_over))
        }
        hint(t(R.string.kcal_eaten, formatWhole(eaten.kcal.roundToInt()), formatWhole(day.plan.targetKcal)))
    }
    row("thirds") {
        macro(R.string.protein, eaten.protein, day.plan.protein)
        macro(R.string.carbs, eaten.carbs, day.plan.carbs)
        macro(R.string.fat, eaten.fat, day.plan.fat)
    }
}

/** Full at the start of the recommended range. */
private fun Ui.macro(name: Int, eaten: Double, target: GramRange) = column("tight") {
    text(t(name), "title small")
    meter(eaten / target.min.coerceAtLeast(1))
    hint(t(R.string.macro_progress, eaten.roundToInt(), target.min, target.max))
}

/** 1250 as "1,25". */
private fun liters(milliliters: Int): String = formatDecimal(milliliters / 1000.0)

private fun Ui.water(day: NutritionDay, nutrition: NutritionViewModel) = scope("water") {
    var isAdjusting by state(false)
    val goal = day.water
    panel({ isAdjusting = !isAdjusting }, isAdjusting) {
        row {
            column("grow tight") {
                text(t(R.string.water), "title", "h2")
                hint(t(R.string.water_progress, liters(day.drunkMl), liters(goal.totalMl)))
            }
            iconButton(Icon.UNDO, t(R.string.water_undo), day.drunkMl > 0) { nutrition.undoDrink() }
        }
        meter(day.drunkMl.toDouble() / goal.totalMl)
        row("thirds") { HydrationPlanner.QUICK_ML.forEach { quietButton(t(R.string.water_add, it)) { nutrition.drink(it) } } }
        if (isAdjusting) {
            hint(t(if (goal.trainingMl > 0) R.string.water_why_training else R.string.water_why, liters(goal.baseMl), liters(goal.trainingMl)))
            stepper(t(R.string.water_adjustment), t(R.string.water_goal, liters(goal.totalMl)), { nutrition.adjustWater(-250) }, { nutrition.adjustWater(250) })
        }
    }
}

private fun Ui.meal(slot: MealSlot, intake: DailyIntake, nutrition: NutritionViewModel, onAdd: () -> Unit, onFavourite: () -> Unit) {
    val entries = intake.entries.filter { it.slot == slot }
    panel(onAdd) {
        row {
            text(t(slot.label), "title grow", "h2")
            if (entries.isEmpty()) icon(Icon.ADD) else text(t(R.string.kcal, formatWhole(intake.of(slot).kcal.roundToInt())), "figure-text")
        }
        entries.forEach { entry ->
            row {
                column("grow tight") {
                    text(entry.name)
                    hint(t(R.string.entry_detail, formatDecimal(entry.grams), formatWhole(entry.nutrients.kcal.roundToInt())))
                }
                iconButton(Icon.CLOSE, t(R.string.remove_entry, entry.name)) { nutrition.delete(entry) }
            }
        }
        if (intake.favouriteItems(slot).size > 1) quietButton(t(R.string.favourite_save), onClick = onFavourite)
    }
}

/** Where the numbers come from, for those who want to know or change it. */
private fun Ui.planDetail(plan: NutritionPlan, profile: UserProfile, nutrition: NutritionViewModel) {
    val difference = plan.targetKcal - plan.tdeeKcal
    val spent = formatWhole(plan.tdeeKcal)
    sectionTitle(t(R.string.plan_detail))
    hint(
        when {
            difference > 0 -> t(R.string.balance_surplus, formatWhole(difference), spent)
            difference < 0 -> t(R.string.balance_deficit, formatWhole(-difference), spent)
            else -> t(R.string.balance_even, spent)
        },
    )
    hint(t(if (plan.formula == BmrFormula.KATCH_MCARDLE) R.string.formula_lean else R.string.formula_weight))
    plan.safetyAdjustment?.let {
        val text = when (it) {
            SafetyAdjustment.NO_DEFICIT_UNDER_18 -> R.string.adjustment_under_18
            SafetyAdjustment.NO_DEFICIT_UNDERWEIGHT -> R.string.adjustment_underweight
            SafetyAdjustment.DEFICIT_LIMITED -> R.string.adjustment_limited
        }
        hint(t(text), IronColors.Chalk)
    }
    segmented(TrainingGoal.entries, profile.goal, { t(it.label) }) { nutrition.save(profile.copy(goal = it)) }
    hint(t(R.string.activity))
    choices(ActivityLevel.entries, { it == profile.activity }, { t(it.label) }) { nutrition.save(profile.copy(activity = it)) }
    quietButton(t(R.string.update_profile)) { Navigator.open(Screen.Profile) }
    hint(t(R.string.nutrition_note))
}

private fun nutrientsText(nutrients: Nutrients): String = t(
    R.string.nutrients_line, formatWhole(nutrients.kcal.roundToInt()), nutrients.protein.roundToInt(), nutrients.carbs.roundToInt(),
    nutrients.fat.roundToInt(),
)

internal fun Ui.foodScreen(graph: Graph, screen: Screen.Food) = scope(screen) {
    val model = model { graph.addFood(FoodDestination(screen.date.toEpochDay(), screen.slot.name)) }
    val catalog = model.catalog.observed()
    val state = model.state.observed() ?: return@scope loading()
    var chosen by state<Food?>(null)
    var form by state<FoodForm?>(null)
    var query by state("")
    val search = { text: String ->
        query = text
        model.search(text)
    }
    val isSearching = query.isNotBlank()
    val foods: Ui.() -> Unit = {
        state.foods.forEach { food ->
            el("button", "line", "type" to "button", "onClick" to { chosen = food }) {
                el("span", "column") {
                    text(food.name, "title", "span")
                    text(t(R.string.food_per_100, formatDecimal(food.per100g.kcal), formatDecimal(food.per100g.protein)), "hint", "span")
                }
            }
        }
    }
    page(
        t(R.string.add_food_to, t(state.slot.label)),
        Navigator::back,
        actions = {
            if (state.added.isNotEmpty()) hint(t(R.string.food_added, state.added.joinToString()), IronColors.Chalk)
            textField(query, t(R.string.search_food), search, "search")
            if (!isSearching) {
                row("halves") {
                    quietButton(t(R.string.recipes)) { Navigator.open(Screen.Recipes(screen.date, screen.slot)) }
                    quietButton(t(R.string.food_create)) { form = FoodForm() }
                }
                if (state.added.isNotEmpty()) mainButton(t(R.string.done), onClick = Navigator::back)
            }
        },
    ) {
        if (isSearching) {
            foods()
            if (state.foods.isEmpty() && state.query == query) {
                hint(t(R.string.food_empty))
                quietButton(t(R.string.food_create)) { form = FoodForm(name = query.trim()) }
            }
            return@page
        }
        if (state.meals.isNotEmpty()) sectionTitle(t(R.string.food_favourites))
        state.meals.forEach { meal ->
            row {
                el("button", "line", "type" to "button", "onClick" to { model.log(meal, catalog) }) { text(meal.name, "title", "span") }
                iconButton(Icon.CLOSE, t(R.string.remove_entry, meal.name)) { model.delete(meal) }
            }
        }
        if (state.foods.isEmpty()) return@page hint(t(R.string.food_start))
        sectionTitle(t(R.string.food_recent))
        foods()
    }
    chosen?.let { food ->
        amountSheet(food, if (food.isCustom) ({ form = FoodForm.of(food) }) else null, { chosen = null }) {
            model.log(food, it)
            search("")
        }
    }
    form?.let { foodSheet(it, { changed -> form = changed }, model, state.foods) { form = null } }
}

/** By portions or by grams, with what it adds up to. */
private fun Ui.amountSheet(food: Food, onEdit: (() -> Unit)?, onDismiss: () -> Unit, onAdd: (Double) -> Unit) = sheet(onDismiss) {
    var grams by state(food.portionGrams)
    var byPortions by state(true)
    var isTyping by state(false)
    val unit = if (byPortions) food.portionGrams else 1.0
    val step = if (byPortions) food.portionGrams / 2 else 10.0
    val label = t(if (byPortions) R.string.portions else R.string.grams)
    val change = { changed: Double -> if (changed > 0 && changed <= Food.MAX_GRAMS) grams = changed }
    text(food.name, "headline", "h2")
    hint(nutrientsText(food.nutrients(grams)))
    segmented(listOf(true, false), byPortions, { t(if (it) R.string.portions else R.string.grams) }) { byPortions = it }
    stepper(label, formatDecimal(grams / unit), { change(grams - step) }, { change(grams + step) }, { isTyping = true }, isLarge = true)
    if (byPortions) hint(t(R.string.portion_detail, food.portionLabel, formatDecimal(food.portionGrams)))
    mainButton(t(R.string.add)) {
        onDismiss()
        onAdd(grams)
    }
    if (onEdit != null) {
        quietButton(t(R.string.food_edit)) {
            onDismiss()
            onEdit()
        }
    }
    if (isTyping) numberDialog(label, formatDecimal(grams / unit), { it > 0 && it * unit <= Food.MAX_GRAMS }, { isTyping = false }) { grams = it * unit }
}

private fun Ui.foodSheet(form: FoodForm, onChange: (FoodForm) -> Unit, model: AddFoodViewModel, foods: List<Food>, onDismiss: () -> Unit) = sheet(onDismiss) {
    val food = form.toFood(t(R.string.food_portion_label)) { "custom_" + UUID.randomUUID() }
    text(t(if (form.id == null) R.string.food_create else R.string.food_edit), "headline", "h2")
    textField(form.name, t(R.string.food_name), { onChange(form.copy(name = it)) }) { it.length <= Food.MAX_NAME_LENGTH }
    hint(t(R.string.food_label_hint))
    row("halves") {
        numberField(form.kcal, R.string.food_kcal, { onChange(form.copy(kcal = it)) }, isDecimal = true)
        numberField(form.protein, R.string.food_protein, { onChange(form.copy(protein = it)) }, isDecimal = true)
    }
    row("halves") {
        numberField(form.carbs, R.string.food_carbs, { onChange(form.copy(carbs = it)) }, isDecimal = true)
        numberField(form.fat, R.string.food_fat, { onChange(form.copy(fat = it)) }, isDecimal = true)
    }
    numberField(form.portion, R.string.food_portion, { onChange(form.copy(portion = it)) }, isDecimal = true)
    mainButton(t(R.string.save), food != null) {
        onDismiss()
        food?.let(model::save)
    }
    if (form.id != null) {
        quietButton(t(R.string.food_delete), isDestructive = true) {
            onDismiss()
            foods.firstOrNull { it.id == form.id }?.let(model::delete)
        }
    }
}

internal fun Ui.recipesScreen(graph: Graph, screen: Screen.Recipes) = scope(screen) {
    val model = model { graph.recipes(RecipesDestination(screen.date.toEpochDay(), screen.slot.name)) }
    val state = model.state.observed() ?: return@scope loading()
    var expanded by state<String?>(null)
    page(
        t(R.string.recipes),
        Navigator::back,
        actions = { choices(MealSlot.entries, { it == state.slot }, { t(it.label) }, scrolls = true) { model.choose(it) } },
    ) {
        if (state.recipes.isEmpty()) return@page hint(t(R.string.recipes_none))
        hint(t(R.string.recipes_target, formatWhole(state.target.kcal.roundToInt()), state.target.protein.roundToInt()))
        state.recipes.forEach { scaled ->
            val id = scaled.recipe.id
            recipe(scaled, expanded == id, { expanded = if (expanded == id) null else id }) { model.log(scaled, Navigator::back) }
        }
    }
}

private fun Ui.recipe(scaled: ScaledRecipe, isExpanded: Boolean, onToggle: () -> Unit, onLog: () -> Unit) = panel(onToggle, isExpanded) {
    val recipe = scaled.recipe
    val nutrients = scaled.nutrients
    text(recipe.name, "figure-text", "h2")
    hint(t(R.string.recipe_summary, recipe.minutes, formatWhole(nutrients.kcal.roundToInt()), nutrients.protein.roundToInt()))
    if (!isExpanded) return@panel
    scaled.ingredients.forEach { twoColumns(it.food.name, amountOf(it)) }
    recipe.steps.forEachIndexed { index, step -> text("${index + 1}. $step") }
    hint(nutrientsText(nutrients))
    quietButton(t(R.string.recipe_log), onClick = onLog)
}

/** "2 (120 g)" for what is counted by pieces and "80 g" for the rest. */
private fun amountOf(ingredient: ScaledIngredient): String {
    val grams = formatDecimal(ingredient.grams)
    val unit = ingredient.unitGrams ?: return t(R.string.recipe_grams, grams)
    return t(R.string.recipe_units, (ingredient.grams / unit).roundToInt(), grams)
}
